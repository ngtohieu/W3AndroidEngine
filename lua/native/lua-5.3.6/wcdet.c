#include "lprefix.h"

#include <limits.h>
#include <stdarg.h>
#include <stdio.h>
#include <time.h>

#include "lua.h"
#include "lauxlib.h"
#include "lstate.h"
#include "ldo.h"
#include "ltable.h"

static void default_print(lua_State *L, const char *s, size_t l) {
  (void)L;
  fwrite(s, sizeof(char), l, stdout);
}

static wc_ctx default_ctx = {NULL, 0x9e3779b97f4a7c15ULL, default_print, 0, 0.0, 0};

void wc_ctx_init(wc_ctx *ctx) {
  ctx->random_hook = NULL;
  ctx->random_state = 0x9e3779b97f4a7c15ULL;
  ctx->print = default_print;
  ctx->time_seconds = 0;
  ctx->clock_seconds = 0.0;
  ctx->zone_offset_seconds = 0;
}

wc_ctx *wc_getctx(lua_State *L) {
  wc_ctx *ctx = *(wc_ctx **)lua_getextraspace(L);
  return ctx != NULL ? ctx : &default_ctx;
}

/* splitmix64: small, fast and the same on every platform */
static uint64_t splitmix(uint64_t *state) {
  uint64_t z = (*state += 0x9e3779b97f4a7c15ULL);
  z = (z ^ (z >> 30)) * 0xbf58476d1ce4e5b9ULL;
  z = (z ^ (z >> 27)) * 0x94d049bb133111ebULL;
  return z ^ (z >> 31);
}

uint64_t wc_random(lua_State *L) {
  wc_ctx *ctx = wc_getctx(L);
  if (ctx->random_hook != NULL)
    return ctx->random_hook(L, ctx);
  return splitmix(&ctx->random_state);
}

void wc_seed_random(lua_State *L, LUA_INTEGER seed) {
  wc_ctx *ctx = wc_getctx(L);
  if (ctx->random_hook == NULL) {
    ctx->random_state = (uint64_t)seed;
    (void)splitmix(&ctx->random_state);
  }
}

/* days from 1970-01-01 of a proleptic Gregorian date (month 1..12) */
static int64_t days_from_civil(int64_t y, int64_t m, int64_t d) {
  int64_t era, yoe, doy, doe;
  y -= m <= 2;
  era = (y >= 0 ? y : y - 399) / 400;
  yoe = y - era * 400;
  doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
  doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
  return era * 146097 + doe - 719468;
}

/* like timegm: fields out of range are normalised, no time zone is involved */
time_t wc_timegm(struct tm *tm) {
  int64_t year = (int64_t)tm->tm_year + 1900;
  int64_t month = tm->tm_mon;
  int64_t days;
  year += month / 12;
  month %= 12;
  if (month < 0) {
    month += 12;
    year -= 1;
  }
  days = days_from_civil(year, month + 1, 1) + (tm->tm_mday - 1);
  return (time_t)(days * 86400 + (int64_t)tm->tm_hour * 3600 + (int64_t)tm->tm_min * 60 + tm->tm_sec);
}

struct tm *wc_gmtime(int64_t t, struct tm *tm) {
  int64_t days = t / 86400, secs = t % 86400;
  int64_t z, era, doe, yoe, y, doy, mp, d, m;
  if (secs < 0) {
    secs += 86400;
    days -= 1;
  }
  z = days + 719468;
  era = (z >= 0 ? z : z - 146096) / 146097;
  doe = z - era * 146097;
  yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
  y = yoe + era * 400;
  doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
  mp = (5 * doy + 2) / 153;
  d = doy - (153 * mp + 2) / 5 + 1;
  m = mp < 10 ? mp + 3 : mp - 9;
  y += m <= 2;
  if (y - 1900 < -INT_MAX || y - 1900 > INT_MAX) return NULL;
  tm->tm_year = (int)(y - 1900);
  tm->tm_mon = (int)(m - 1);
  tm->tm_mday = (int)d;
  tm->tm_hour = (int)(secs / 3600);
  tm->tm_min = (int)(secs / 60 % 60);
  tm->tm_sec = (int)(secs % 60);
  tm->tm_wday = (int)((((days % 7) + 7) + 4) % 7);  /* 1970-01-01 was a Thursday */
  tm->tm_yday = (int)(days - days_from_civil(y, 1, 1));
  tm->tm_isdst = 0;
  return tm;
}

static const char *const wc_days[] = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
static const char *const wc_months[] = {"January", "February", "March", "April", "May", "June", "July", "August",
                                        "September", "October", "November", "December"};

static int wc_isleap(int64_t y) {
  return (y % 4 == 0 && y % 100 != 0) || y % 400 == 0;
}

/* the ISO 8601 week number, and the year it belongs to */
static int wc_isoweek(const struct tm *tm, int64_t *isoyear) {
  int64_t year = (int64_t)tm->tm_year + 1900;
  int wday = (tm->tm_wday + 6) % 7;  /* Monday 0 */
  int week = (tm->tm_yday - wday + 10) / 7;
  if (week < 1) {
    year -= 1;
    week = (tm->tm_yday + (wc_isleap(year) ? 366 : 365) - wday + 10) / 7;
  }
  else if (week == 53 && tm->tm_yday - wday + 3 >= (wc_isleap(year) ? 366 : 365)) {
    week = 1;  /* the Thursday of the week is in the next year */
    year += 1;
  }
  *isoyear = year;
  return week;
}

static size_t wc_put(char *buf, size_t max, size_t at, const char *fmt, ...) {
  va_list ap;
  int n;
  if (at + 1 >= max) return at;
  va_start(ap, fmt);
  n = vsnprintf(buf + at, max - at, fmt, ap);
  va_end(ap);
  if (n < 0) return at;
  return at + ((size_t)n < max - at ? (size_t)n : max - at - 1);
}

static int wc_yy(int64_t year) {
  return (int)(((year % 100) + 100) % 100);
}

static size_t wc_conv(char *buf, size_t max, size_t at, char c, const struct tm *tm, LUA_INTEGER off, int utc) {
  int64_t year = (int64_t)tm->tm_year + 1900;
  int64_t isoyear;
  int hour12 = tm->tm_hour % 12 == 0 ? 12 : tm->tm_hour % 12;
  int wday = tm->tm_wday < 0 || tm->tm_wday > 6 ? 0 : tm->tm_wday;
  int mon = tm->tm_mon < 0 || tm->tm_mon > 11 ? 0 : tm->tm_mon;
  const char *ampm = tm->tm_hour < 12 ? "AM" : "PM";
  switch (c) {
    case 'a': return wc_put(buf, max, at, "%.3s", wc_days[wday]);
    case 'A': return wc_put(buf, max, at, "%s", wc_days[wday]);
    case 'b': case 'h': return wc_put(buf, max, at, "%.3s", wc_months[mon]);
    case 'B': return wc_put(buf, max, at, "%s", wc_months[mon]);
    case 'c':
      at = wc_conv(buf, max, at, 'x', tm, off, utc);
      at = wc_put(buf, max, at, " ");
      return wc_conv(buf, max, at, 'X', tm, off, utc);
    case 'C': return wc_put(buf, max, at, "%02lld", (long long)(year / 100));
    case 'd': return wc_put(buf, max, at, "%02d", tm->tm_mday);
    case 'D': case 'x': return wc_put(buf, max, at, "%02d/%02d/%02d", tm->tm_mon + 1, tm->tm_mday, wc_yy(year));
    case 'e': return wc_put(buf, max, at, "%2d", tm->tm_mday);
    case 'F': return wc_put(buf, max, at, "%04lld-%02d-%02d", (long long)year, tm->tm_mon + 1, tm->tm_mday);
    case 'g': (void)wc_isoweek(tm, &isoyear); return wc_put(buf, max, at, "%02d", wc_yy(isoyear));
    case 'G': (void)wc_isoweek(tm, &isoyear); return wc_put(buf, max, at, "%lld", (long long)isoyear);
    case 'H': return wc_put(buf, max, at, "%02d", tm->tm_hour);
    case 'I': return wc_put(buf, max, at, "%02d", hour12);
    case 'j': return wc_put(buf, max, at, "%03d", tm->tm_yday + 1);
    case 'm': return wc_put(buf, max, at, "%02d", tm->tm_mon + 1);
    case 'M': return wc_put(buf, max, at, "%02d", tm->tm_min);
    case 'n': return wc_put(buf, max, at, "\n");
    case 'p': return wc_put(buf, max, at, "%s", ampm);
    case 'r': return wc_put(buf, max, at, "%02d:%02d:%02d %s", hour12, tm->tm_min, tm->tm_sec, ampm);
    case 'R': return wc_put(buf, max, at, "%02d:%02d", tm->tm_hour, tm->tm_min);
    case 'S': return wc_put(buf, max, at, "%02d", tm->tm_sec);
    case 't': return wc_put(buf, max, at, "\t");
    case 'T': case 'X': return wc_put(buf, max, at, "%02d:%02d:%02d", tm->tm_hour, tm->tm_min, tm->tm_sec);
    case 'u': return wc_put(buf, max, at, "%d", wday == 0 ? 7 : wday);
    case 'U': return wc_put(buf, max, at, "%02d", (tm->tm_yday + 7 - wday) / 7);
    case 'V': return wc_put(buf, max, at, "%02d", wc_isoweek(tm, &isoyear));
    case 'w': return wc_put(buf, max, at, "%d", wday);
    case 'W': return wc_put(buf, max, at, "%02d", (tm->tm_yday + 7 - (wday + 6) % 7) / 7);
    case 'y': return wc_put(buf, max, at, "%02d", wc_yy(year));
    case 'Y': return wc_put(buf, max, at, "%lld", (long long)year);
    case 'z': case 'Z': {
      LUA_INTEGER o = utc ? 0 : off;
      LUA_INTEGER a = o < 0 ? -o : o;
      if (c == 'Z' && o == 0) return wc_put(buf, max, at, "UTC");
      return wc_put(buf, max, at, c == 'z' ? "%c%02d%02d" : "UTC%c%02d:%02d", o < 0 ? '-' : '+', (int)(a / 3600),
                    (int)(a / 60 % 60));
    }
    case '%': return wc_put(buf, max, at, "%%");
    default: return at;
  }
}

size_t wc_strftime(char *buf, size_t max, const char *conv, const struct tm *tm, LUA_INTEGER zone_offset, int utc) {
  /* the E and O modifiers ask for the locale's alternative forms; the C locale has none */
  char c = (conv[0] == 'E' || conv[0] == 'O') && conv[1] != '\0' ? conv[1] : conv[0];
  if (max == 0) return 0;
  buf[0] = '\0';
  return wc_conv(buf, max, 0, c, tm, zone_offset, utc);
}

typedef struct { wc_pfn f; void *ud; } ProtectData;

static void protect_call (lua_State *L, void *ud) {
  ProtectData *pd = (ProtectData *)ud;
  pd->f(L, pd->ud);
}

int wc_protect (lua_State *L, wc_pfn f, void *ud) {
  ProtectData pd;
  pd.f = f;
  pd.ud = ud;
  return luaD_rawrunprotected(L, protect_call, &pd);
}

unsigned int wc_objects (lua_State *L) {
  return G(L)->wcobjects;
}

/* WC-PERSIST: saving looks every object up in tables of its own; the game that goes on must number the objects of the
** script as one that was not saved does */
void wc_forgetobjects (lua_State *L, unsigned int count) {
  global_State *g = G(L);
  GCObject *lists[4];
  int i;
  if (g->wcobjects <= count) return;
  lists[0] = g->allgc;
  lists[1] = g->finobj;
  lists[2] = g->tobefnz;
  lists[3] = g->fixedgc;
  for (i = 0; i < 4; i++) {
    GCObject *o;
    for (o = lists[i]; o != NULL; o = o->next) {
      if (o->wcid > count) o->wcid = 0;
    }
  }
  if (g->mainthread->wcid > count) g->mainthread->wcid = 0;
  g->wcobjects = count;
}

void wc_saveobjects (lua_State *L, unsigned int count) {
  G(L)->wcsaved = count;
}

void wc_copytable (lua_State *L, int idx) {
  Table *from, *to;
  idx = lua_absindex(L, idx);
  luaL_checktype(L, idx, LUA_TTABLE);
  lua_newtable(L);
  from = (Table *)lua_topointer(L, idx);
  to = (Table *)lua_topointer(L, -1);
  luaH_copyinto(L, to, from);
  if (lua_getmetatable(L, idx)) lua_setmetatable(L, -2);
}

void wc_exchangetables (lua_State *L, int a, int b) {
  luaL_checktype(L, a, LUA_TTABLE);
  luaL_checktype(L, b, LUA_TTABLE);
  luaH_exchange(L, (Table *)lua_topointer(L, a), (Table *)lua_topointer(L, b));
}

/* WC-PERSIST: the names of the functions of the loaded standard libraries ("__wc.lib.<library>.<function>") */
static void permfunctions(lua_State *L, int perms, const char *libname, int forUnpersist) {
  int lib = lua_gettop(L);
  lua_pushnil(L);
  while (lua_next(L, lib) != 0) {
    if (lua_iscfunction(L, -1) && lua_type(L, -2) == LUA_TSTRING) {
      if (forUnpersist) {
        lua_pushfstring(L, "__wc.lib.%s.%s", libname, lua_tostring(L, -2));  /* key value name */
        lua_pushvalue(L, -2);
        lua_rawset(L, perms);
      }
      else {
        /* a name the caller gave the function stays: a script may keep a native under another global */
        lua_pushvalue(L, -1);
        if (lua_rawget(L, perms) == LUA_TNIL) {
          lua_pop(L, 1);
          lua_pushvalue(L, -1);
          lua_pushfstring(L, "__wc.lib.%s.%s", libname, lua_tostring(L, -3));  /* key value value name */
          lua_rawset(L, perms);
        }
        else {
          lua_pop(L, 1);
        }
      }
    }
    lua_pop(L, 1);
  }
}

void wc_populateperms (lua_State *L, int forUnpersist) {
  static const char *const libs[] = {"_G", "coroutine", "table", "string", "math", "utf8", "os", "debug", NULL};
  int perms = lua_gettop(L);
  int i;
  luaL_checkstack(L, 8, NULL);
  wc_permbaselib(L, forUnpersist);
  wc_permcorolib(L, forUnpersist);
  wc_permstrlib(L, forUnpersist);
  wc_permutf8lib(L, forUnpersist);
  if (lua_getfield(L, LUA_REGISTRYINDEX, "_LOADED") != LUA_TTABLE) {
    lua_pop(L, 1);
    return;
  }
  for (i = 0; libs[i] != NULL; i++) {
    if (lua_getfield(L, -1, libs[i]) == LUA_TTABLE) permfunctions(L, perms, libs[i], forUnpersist);
    lua_pop(L, 1);
  }
  lua_pop(L, 1);
}
