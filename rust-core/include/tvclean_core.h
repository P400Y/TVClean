#ifndef TVClean_CORE_H
#define TVClean_CORE_H

#include <stdint.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct {
    uint32_t command;
    uint32_t arg0;
    uint32_t arg1;
    uint32_t payload_length;
    uint32_t checksum;
    uint8_t valid;
} TvCleanAdbHeader;

/**
 * Encodes an ADB wire packet (24-byte little-endian header + optional payload)
 * directly into caller-provided `out_buf` (must have capacity >= 24 + payload_len).
 * Returns total bytes written, or 0 on invalid buffer/payload overflow.
 */
size_t tvclean_encode_adb_packet(
    uint32_t command,
    uint32_t arg0,
    uint32_t arg1,
    const uint8_t *payload_ptr,
    size_t payload_len,
    uint8_t *out_buf,
    size_t out_capacity
);

/**
 * Validates and decodes a 24-byte ADB wire header with zero heap allocation.
 */
TvCleanAdbHeader tvclean_decode_adb_header(const uint8_t *header_ptr, size_t len);

/**
 * Classifies an installed Android TV package name + APK path into
 * SAFE_TO_REVIEW | CAUTION | SYSTEM_CRITICAL and returns a NUL-terminated JSON string.
 * Caller must release via `tvclean_free_string`.
 */
char *tvclean_classify_package_json(
    const char *package_name,
    const char *apk_path,
    uint8_t is_disabled
);

/**
 * Validates a TVClean action (`action` + optional argument `arg0`/`arg1`) and returns
 * a NUL-terminated JSON payload containing either `{ "ok": true, "command": ..., ... }`
 * or `{ "ok": false, "error": ... }`. Caller must release via `tvclean_free_string`.
 */
char *tvclean_validate_action_json(
    const char *action,
    const char *arg0,
    const char *arg1
);

/**
 * Frees any string returned by tvclean_core C-ABI functions.
 */
void tvclean_free_string(char *ptr);

#ifdef __cplusplus
}
#endif

#endif /* TVClean_CORE_H */
