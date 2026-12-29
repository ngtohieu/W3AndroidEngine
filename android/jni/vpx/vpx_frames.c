#include <jni.h>
#include <malloc.h>
#include <stdint.h>
#include <stdlib.h>

#include <android/bitmap.h>
#include <android/native_window_jni.h>

#include "vpx/vp8dx.h"
#include "vpx/vpx_decoder.h"

/* The launcher's VP9 decoder: packets in, the last picture scaled and converted to RGBA out. */
typedef struct {
    vpx_codec_ctx_t codec;
    const vpx_image_t *image; /* valid until the next packet */
    /* Where each column of the output lies in the luma and the chroma plane. */
    struct Tap *columns;
    int width, image_width, shift;
} Decoder;

/* One output column or row: the source sample left of or above it, the one after it and that one's weight of 256. */
typedef struct Tap {
    int first, second, weight;
} Tap;

static Tap tap(int at, int size, int source) {
    /* pixel centres in 1/256 of a source sample */
    int64_t position = ((int64_t) (2 * at + 1) * source * 128) / size - 128;
    Tap result;
    if (position < 0) {
        position = 0;
    }
    result.first = (int) (position >> 8);
    result.weight = (int) (position & 255);
    if (result.first >= source - 1) {
        result.first = source - 1;
        result.weight = 0;
    }
    result.second = result.weight ? result.first + 1 : result.first;
    return result;
}

JNIEXPORT jlong JNICALL Java_com_etheller_warsmash_android_Vp9Decoder_create(JNIEnv *env, jclass type, jint threads) {
    Decoder *decoder = calloc(1, sizeof(Decoder));
    vpx_codec_dec_cfg_t config = { (unsigned int) threads, 0, 0 };
    (void) env;
    (void) type;
    if (decoder == NULL) {
        return 0;
    }
    if (vpx_codec_dec_init(&decoder->codec, vpx_codec_vp9_dx(), &config, 0) != VPX_CODEC_OK) {
        free(decoder);
        return 0;
    }
    if (threads > 1) {
        /* both only speed decoding up, so a refusal is no failure */
        vpx_codec_control(&decoder->codec, VP9D_SET_ROW_MT, 1);
        vpx_codec_control(&decoder->codec, VP9D_SET_LOOP_FILTER_OPT, 1);
    }
    return (jlong) (intptr_t) decoder;
}

/* 1 when the packet gave a picture, 0 when it gave none, else minus libvpx's error. */
JNIEXPORT jint JNICALL Java_com_etheller_warsmash_android_Vp9Decoder_decode(JNIEnv *env, jclass type, jlong handle,
        jobject packet, jint size) {
    Decoder *decoder = (Decoder *) (intptr_t) handle;
    const uint8_t *data = (*env)->GetDirectBufferAddress(env, packet);
    vpx_codec_iter_t iterator = NULL;
    vpx_codec_err_t result;
    (void) type;
    decoder->image = NULL;
    if (data == NULL) {
        return -VPX_CODEC_INVALID_PARAM;
    }
    result = vpx_codec_decode(&decoder->codec, data, (unsigned int) size, NULL, 0);
    if (result != VPX_CODEC_OK) {
        return -(jint) result;
    }
    decoder->image = vpx_codec_get_frame(&decoder->codec, &iterator);
    return decoder->image != NULL;
}

/* {width, height, bits per sample, colour space, full range} of the last picture. */
JNIEXPORT void JNICALL Java_com_etheller_warsmash_android_Vp9Decoder_describe(JNIEnv *env, jclass type, jlong handle,
        jintArray out) {
    const vpx_image_t *image = ((Decoder *) (intptr_t) handle)->image;
    jint values[5] = { 0, 0, 0, 0, 0 };
    (void) type;
    if (image != NULL) {
        values[0] = (jint) image->d_w;
        values[1] = (jint) image->d_h;
        values[2] = (jint) image->bit_depth;
        values[3] = (jint) image->cs;
        values[4] = image->range == VPX_CR_FULL_RANGE;
    }
    (*env)->SetIntArrayRegion(env, out, 0, 5, values);
}

static inline uint32_t channel(int value) {
    value >>= 16;
    return value < 0 ? 0 : value > 255 ? 255 : (uint32_t) value;
}

/* The two source rows an output row lies between, blended into one; the compiler vectorizes these loops. */
static void blend(uint16_t *restrict out, const uint8_t *plane, int stride, Tap y, int count, int wide) {
    const uint8_t *top = plane + y.first * stride;
    const uint8_t *bottom = plane + y.second * stride;
    int x;
    if (wide) {
        const uint16_t *restrict a = (const uint16_t *) top;
        const uint16_t *restrict b = (const uint16_t *) bottom;
        for (x = 0; x < count; x++) {
            out[x] = (uint16_t) (((uint32_t) a[x] * (uint32_t) (256 - y.weight)
                    + (uint32_t) b[x] * (uint32_t) y.weight + 128) >> 8);
        }
    }
    else {
        for (x = 0; x < count; x++) {
            out[x] = (uint16_t) ((top[x] * (256 - y.weight) + bottom[x] * y.weight + 128) >> 8);
        }
    }
}

static inline int pick(const uint16_t *row, Tap x) {
    return (row[x.first] * (256 - x.weight) + row[x.second] * x.weight + 128) >> 8;
}

/* One output row of samples into pixels; kept apart from the resampling so that the compiler vectorizes it. */
static void convert(uint32_t *restrict out, const uint16_t *restrict y, const uint16_t *restrict u,
        const uint16_t *restrict v, int width, const jint *restrict k) {
    const int black = k[0], zero = k[1], scale = k[2], red = k[3], green_u = k[4], green_v = k[5], blue = k[6];
    int x;
    for (x = 0; x < width; x++) {
        const int luma = scale * (y[x] - black) + 32768;
        const int cb = u[x] - zero;
        const int cr = v[x] - zero;
        out[x] = 0xff000000u | channel(luma + red * cr) | (channel(luma + green_u * cb + green_v * cr) << 8)
                | (channel(luma + blue * cb) << 16);
    }
}

/*
 * Draws the last picture into width x height RGBA pixels. k is {luma black, chroma zero, luma scale, red of Cr, green
 * of Cb, green of Cr, blue of Cb}, the factors in 1/65536 (YuvMatrix).
 */
static int draw(Decoder *decoder, uint8_t *pixels, int stride, int width, int height, const jint *k) {
    const vpx_image_t *image = decoder->image;
    const int wide = (image->fmt & VPX_IMG_FMT_HIGHBITDEPTH) != 0;
    const int image_width = (int) image->d_w;
    const int chroma_width = (int) ((image->d_w + image->x_chroma_shift) >> image->x_chroma_shift);
    const int chroma_height = (int) ((image->d_h + image->y_chroma_shift) >> image->y_chroma_shift);
    uint16_t *luma_row, *cb_row, *cr_row, *y_out, *cb_out, *cr_out;
    int x, row;
    if (decoder->width != width || decoder->image_width != image_width
            || decoder->shift != (int) image->x_chroma_shift) {
        /* the taps of every output column, behind them three blended source rows and three resampled output rows */
        Tap *columns = realloc(decoder->columns, (size_t) width * 2 * sizeof(Tap)
                + (size_t) (image_width + width) * 3 * sizeof(uint16_t));
        if (columns == NULL) {
            return 0;
        }
        for (x = 0; x < width; x++) {
            columns[2 * x] = tap(x, width, image_width);
            columns[2 * x + 1] = tap(x, width, chroma_width);
        }
        decoder->columns = columns;
        decoder->width = width;
        decoder->image_width = image_width;
        decoder->shift = (int) image->x_chroma_shift;
    }
    luma_row = (uint16_t *) (decoder->columns + 2 * width);
    cb_row = luma_row + image_width;
    cr_row = cb_row + image_width;
    y_out = cr_row + image_width;
    cb_out = y_out + width;
    cr_out = cb_out + width;
    for (row = 0; row < height; row++) {
        const Tap luma_y = tap(row, height, (int) image->d_h);
        const Tap chroma_y = tap(row, height, chroma_height);
        const Tap *column = decoder->columns;
        blend(luma_row, image->planes[VPX_PLANE_Y], image->stride[VPX_PLANE_Y], luma_y, image_width, wide);
        blend(cb_row, image->planes[VPX_PLANE_U], image->stride[VPX_PLANE_U], chroma_y, chroma_width, wide);
        blend(cr_row, image->planes[VPX_PLANE_V], image->stride[VPX_PLANE_V], chroma_y, chroma_width, wide);
        for (x = 0; x < width; x++, column += 2) {
            y_out[x] = (uint16_t) pick(luma_row, column[0]);
            cb_out[x] = (uint16_t) pick(cb_row, column[1]);
            cr_out[x] = (uint16_t) pick(cr_row, column[1]);
        }
        convert((uint32_t *) (pixels + (size_t) row * stride), y_out, cb_out, cr_out, width, k);
    }
    return 1;
}

JNIEXPORT jboolean JNICALL Java_com_etheller_warsmash_android_Vp9Decoder_drawSurface(JNIEnv *env, jclass type,
        jlong handle, jobject surface, jint width, jint height, jintArray factors) {
    Decoder *decoder = (Decoder *) (intptr_t) handle;
    ANativeWindow *window;
    ANativeWindow_Buffer buffer;
    jint k[7];
    int drawn = 0;
    (void) type;
    (*env)->GetIntArrayRegion(env, factors, 0, 7, k);
    if (decoder->image == NULL) {
        return JNI_FALSE;
    }
    window = ANativeWindow_fromSurface(env, surface);
    if (window == NULL) {
        return JNI_FALSE;
    }
    if (ANativeWindow_setBuffersGeometry(window, width, height, WINDOW_FORMAT_RGBA_8888) == 0
            && ANativeWindow_lock(window, &buffer, NULL) == 0) {
        if (buffer.width == width && buffer.height == height) {
            drawn = draw(decoder, buffer.bits, buffer.stride * 4, width, height, k);
        }
        drawn = ANativeWindow_unlockAndPost(window) == 0 && drawn;
    }
    ANativeWindow_release(window);
    return drawn ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_com_etheller_warsmash_android_Vp9Decoder_drawBitmap(JNIEnv *env, jclass type,
        jlong handle, jobject bitmap, jintArray factors) {
    Decoder *decoder = (Decoder *) (intptr_t) handle;
    AndroidBitmapInfo info;
    void *pixels;
    jint k[7];
    int drawn;
    (void) type;
    (*env)->GetIntArrayRegion(env, factors, 0, 7, k);
    if (decoder->image == NULL || AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS
            || info.format != ANDROID_BITMAP_FORMAT_RGBA_8888
            || AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return JNI_FALSE;
    }
    drawn = draw(decoder, pixels, (int) info.stride, (int) info.width, (int) info.height, k);
    AndroidBitmap_unlockPixels(env, bitmap);
    return drawn ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_com_etheller_warsmash_android_Vp9Decoder_destroy(JNIEnv *env, jclass type, jlong handle) {
    Decoder *decoder = (Decoder *) (intptr_t) handle;
    (void) env;
    (void) type;
    vpx_codec_destroy(&decoder->codec);
    free(decoder->columns);
    free(decoder);
    /* The frame buffers are tens of megabytes, which the allocator would otherwise keep for itself. */
    mallopt(M_PURGE, 0);
}
