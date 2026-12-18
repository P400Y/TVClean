use std::ffi::{CStr, CString};
use std::os::raw::c_char;
use std::slice;

use crate::adb_protocol::{decode_header, encode_into};
use crate::command_validator::build_action_command;
use crate::package_classifier::classify;

#[repr(C)]
pub struct TvCleanAdbHeader {
    pub command: u32,
    pub arg0: u32,
    pub arg1: u32,
    pub payload_length: u32,
    pub checksum: u32,
    pub valid: u8,
}

fn json_escape(input: &str) -> String {
    let mut out = String::with_capacity(input.len() + 4);
    for ch in input.chars() {
        match ch {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c => out.push(c),
        }
    }
    out
}

unsafe fn cstr_to_str<'a>(ptr: *const c_char) -> &'a str {
    if ptr.is_null() {
        ""
    } else {
        CStr::from_ptr(ptr).to_str().unwrap_or("")
    }
}

fn into_raw_c_string(s: String) -> *mut c_char {
    CString::new(s)
        .unwrap_or_else(|_| CString::new("{\"ok\":false,\"error\":\"Invalid UTF-8\"}").unwrap())
        .into_raw()
}

#[no_mangle]
pub unsafe extern "C" fn tvclean_encode_adb_packet(
    command: u32,
    arg0: u32,
    arg1: u32,
    payload_ptr: *const u8,
    payload_len: usize,
    out_buf: *mut u8,
    out_capacity: usize,
) -> usize {
    if out_buf.is_null() || (payload_len > 0 && payload_ptr.is_null()) {
        return 0;
    }
    let payload = if payload_len == 0 {
        &[]
    } else {
        slice::from_raw_parts(payload_ptr, payload_len)
    };
    let out_slice = slice::from_raw_parts_mut(out_buf, out_capacity);
    encode_into(command, arg0, arg1, payload, out_slice).unwrap_or(0)
}

#[no_mangle]
pub unsafe extern "C" fn tvclean_decode_adb_header(
    header_ptr: *const u8,
    len: usize,
) -> TvCleanAdbHeader {
    if header_ptr.is_null() {
        return TvCleanAdbHeader {
            command: 0,
            arg0: 0,
            arg1: 0,
            payload_length: 0,
            checksum: 0,
            valid: 0,
        };
    }
    let bytes = slice::from_raw_parts(header_ptr, len);
    match decode_header(bytes) {
        Ok(h) => TvCleanAdbHeader {
            command: h.command,
            arg0: h.arg0,
            arg1: h.arg1,
            payload_length: h.length,
            checksum: h.checksum,
            valid: 1,
        },
        Err(_) => TvCleanAdbHeader {
            command: 0,
            arg0: 0,
            arg1: 0,
            payload_length: 0,
            checksum: 0,
            valid: 0,
        },
    }
}

#[no_mangle]
pub unsafe extern "C" fn tvclean_classify_package_json(
    package_name: *const c_char,
    apk_path: *const c_char,
    is_disabled: u8,
) -> *mut c_char {
    let pkg = cstr_to_str(package_name);
    let path = cstr_to_str(apk_path);
    let classified = classify(pkg, path, is_disabled != 0);
    let json = format!(
        "{{\"packageName\":\"{}\",\"displayName\":\"{}\",\"apkPath\":\"{}\",\"origin\":\"{}\",\"risk\":\"{}\",\"isDisabled\":{},\"advisory\":\"{}\"}}",
        json_escape(&classified.package_name),
        json_escape(&classified.display_name),
        json_escape(&classified.apk_path),
        classified.origin.as_str(),
        classified.risk.as_str(),
        if classified.is_disabled { "true" } else { "false" },
        json_escape(classified.advisory),
    );
    into_raw_c_string(json)
}

#[no_mangle]
pub unsafe extern "C" fn tvclean_validate_action_json(
    action: *const c_char,
    arg0: *const c_char,
    arg1: *const c_char,
) -> *mut c_char {
    let act = cstr_to_str(action);
    let a0 = cstr_to_str(arg0);
    let a1 = cstr_to_str(arg1);
    let json = match build_action_command(act, a0, a1) {
        Ok(cmd) => format!(
            "{{\"ok\":true,\"command\":\"{}\",\"explanation\":\"{}\",\"reversibleNote\":\"{}\"}}",
            json_escape(&cmd.command),
            json_escape(&cmd.explanation),
            json_escape(cmd.reversible_note.as_deref().unwrap_or("")),
        ),
        Err(err) => format!("{{\"ok\":false,\"error\":\"{}\"}}", json_escape(&err)),
    };
    into_raw_c_string(json)
}

#[no_mangle]
pub unsafe extern "C" fn tvclean_free_string(ptr: *mut c_char) {
    if !ptr.is_null() {
        drop(CString::from_raw(ptr));
    }
}
