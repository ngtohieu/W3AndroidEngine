# libvpx's VP9 decoder alone, with the headers its configure and rtcd.pl wrote for each ABI (config/<abi>), so
# that a build needs neither perl nor an assembler: NEON intrinsics on arm, plain C on x86_64.
set(VPX_SOURCES
    libvpx/vp9/common/vp9_alloccommon.c
    libvpx/vp9/common/vp9_blockd.c
    libvpx/vp9/common/vp9_common_data.c
    libvpx/vp9/common/vp9_entropy.c
    libvpx/vp9/common/vp9_entropymode.c
    libvpx/vp9/common/vp9_entropymv.c
    libvpx/vp9/common/vp9_filter.c
    libvpx/vp9/common/vp9_frame_buffers.c
    libvpx/vp9/common/vp9_idct.c
    libvpx/vp9/common/vp9_loopfilter.c
    libvpx/vp9/common/vp9_mvref_common.c
    libvpx/vp9/common/vp9_pred_common.c
    libvpx/vp9/common/vp9_quant_common.c
    libvpx/vp9/common/vp9_reconinter.c
    libvpx/vp9/common/vp9_reconintra.c
    libvpx/vp9/common/vp9_rtcd.c
    libvpx/vp9/common/vp9_scale.c
    libvpx/vp9/common/vp9_scan.c
    libvpx/vp9/common/vp9_seg_common.c
    libvpx/vp9/common/vp9_thread_common.c
    libvpx/vp9/common/vp9_tile_common.c
    libvpx/vp9/decoder/vp9_decodeframe.c
    libvpx/vp9/decoder/vp9_decodemv.c
    libvpx/vp9/decoder/vp9_decoder.c
    libvpx/vp9/decoder/vp9_detokenize.c
    libvpx/vp9/decoder/vp9_dsubexp.c
    libvpx/vp9/decoder/vp9_job_queue.c
    libvpx/vp9/vp9_dx_iface.c
    libvpx/vp9/vp9_iface_common.c
    libvpx/vpx/src/vpx_codec.c
    libvpx/vpx/src/vpx_decoder.c
    libvpx/vpx/src/vpx_encoder.c
    libvpx/vpx/src/vpx_image.c
    libvpx/vpx_dsp/bitreader.c
    libvpx/vpx_dsp/bitreader_buffer.c
    libvpx/vpx_dsp/intrapred.c
    libvpx/vpx_dsp/inv_txfm.c
    libvpx/vpx_dsp/loopfilter.c
    libvpx/vpx_dsp/prob.c
    libvpx/vpx_dsp/skin_detection.c
    libvpx/vpx_dsp/vpx_convolve.c
    libvpx/vpx_dsp/vpx_dsp_rtcd.c
    libvpx/vpx_mem/vpx_mem.c
    libvpx/vpx_scale/generic/gen_scalers.c
    libvpx/vpx_scale/generic/vpx_scale.c
    libvpx/vpx_scale/generic/yv12config.c
    libvpx/vpx_scale/generic/yv12extend.c
    libvpx/vpx_scale/vpx_scale_rtcd.c
    libvpx/vpx_util/vpx_thread.c
    libvpx/vpx_util/vpx_write_yuv_frame.c
)
if(ANDROID_ABI MATCHES "^arm")
    list(APPEND VPX_SOURCES
        libvpx/vp9/common/arm/neon/vp9_highbd_iht16x16_add_neon.c
        libvpx/vp9/common/arm/neon/vp9_highbd_iht4x4_add_neon.c
        libvpx/vp9/common/arm/neon/vp9_highbd_iht8x8_add_neon.c
        libvpx/vp9/common/arm/neon/vp9_iht16x16_add_neon.c
        libvpx/vp9/common/arm/neon/vp9_iht4x4_add_neon.c
        libvpx/vp9/common/arm/neon/vp9_iht8x8_add_neon.c
        libvpx/vpx_dsp/arm/highbd_idct16x16_add_neon.c
        libvpx/vpx_dsp/arm/highbd_idct32x32_1024_add_neon.c
        libvpx/vpx_dsp/arm/highbd_idct32x32_135_add_neon.c
        libvpx/vpx_dsp/arm/highbd_idct32x32_34_add_neon.c
        libvpx/vpx_dsp/arm/highbd_idct32x32_add_neon.c
        libvpx/vpx_dsp/arm/highbd_idct4x4_add_neon.c
        libvpx/vpx_dsp/arm/highbd_idct8x8_add_neon.c
        libvpx/vpx_dsp/arm/highbd_intrapred_neon.c
        libvpx/vpx_dsp/arm/highbd_loopfilter_neon.c
        libvpx/vpx_dsp/arm/highbd_vpx_convolve8_neon.c
        libvpx/vpx_dsp/arm/highbd_vpx_convolve_avg_neon.c
        libvpx/vpx_dsp/arm/highbd_vpx_convolve_copy_neon.c
        libvpx/vpx_dsp/arm/idct16x16_1_add_neon.c
        libvpx/vpx_dsp/arm/idct16x16_add_neon.c
        libvpx/vpx_dsp/arm/idct32x32_135_add_neon.c
        libvpx/vpx_dsp/arm/idct32x32_1_add_neon.c
        libvpx/vpx_dsp/arm/idct32x32_34_add_neon.c
        libvpx/vpx_dsp/arm/idct32x32_add_neon.c
        libvpx/vpx_dsp/arm/idct4x4_1_add_neon.c
        libvpx/vpx_dsp/arm/idct4x4_add_neon.c
        libvpx/vpx_dsp/arm/idct8x8_1_add_neon.c
        libvpx/vpx_dsp/arm/idct8x8_add_neon.c
        libvpx/vpx_dsp/arm/intrapred_neon.c
        libvpx/vpx_dsp/arm/loopfilter_neon.c
        libvpx/vpx_dsp/arm/vpx_convolve8_neon.c
        libvpx/vpx_dsp/arm/vpx_convolve_avg_neon.c
        libvpx/vpx_dsp/arm/vpx_convolve_copy_neon.c
        libvpx/vpx_dsp/arm/vpx_convolve_neon.c
        libvpx/vpx_dsp/arm/vpx_scaled_convolve8_neon.c
    )
endif()
if(ANDROID_ABI STREQUAL "arm64-v8a")
    list(APPEND VPX_SOURCES
        libvpx/vpx_ports/aarch64_cpudetect.c
    )
endif()
if(ANDROID_ABI STREQUAL "armeabi-v7a")
    list(APPEND VPX_SOURCES
        libvpx/vpx_ports/aarch32_cpudetect.c
    )
endif()

add_library(w3avpx SHARED
    vpx_frames.c
    config/${ANDROID_ABI}/vpx_config.c
    ${VPX_SOURCES})
target_include_directories(w3avpx PRIVATE config/${ANDROID_ABI} libvpx)
target_compile_options(w3avpx PRIVATE -O2 -fvisibility=hidden -ffunction-sections -fdata-sections)
# Devices with 16 KB pages load only libraries aligned to them.
target_link_options(w3avpx PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384)
target_link_libraries(w3avpx android jnigraphics)
