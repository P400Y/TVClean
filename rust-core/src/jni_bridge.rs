use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jboolean, jint, jintArray};
use jni::JNIEnv;

use crate::adb_protocol::{decode_header, encode_packet};
use crate::package_classifier::classify;

#[no_mangle]
pub extern "system" fn Java_com_tvclean_core_adb_RustCoreBridge_nativeEncodePacket<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    command: jint,
    arg0: jint,
    arg1: jint,
    payload: JByteArray<'local>,
) -> JByteArray<'local> {
    let payload_vec = env.convert_byte_array(payload).unwrap_or_default();
    let encoded = encode_packet(command as u32, arg0 as u32, arg1 as u32, &payload_vec)
        .unwrap_or_default();
    env.byte_array_from_slice(&encoded)
        .unwrap_or_else(|_| env.new_byte_array(0).unwrap())
}

#[no_mangle]
pub extern "system" fn Java_com_tvclean_core_adb_RustCoreBridge_nativeDecodeHeader<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    header_bytes: JByteArray<'local>,
) -> jintArray {
    let bytes = env.convert_byte_array(header_bytes).unwrap_or_default();
    let out = env.new_int_array(6).unwrap();
    match decode_header(&bytes) {
        Ok(h) => {
            let vals: [jint; 6] = [
                1,
                h.command as jint,
                h.arg0 as jint,
                h.arg1 as jint,
                h.length as jint,
                h.checksum as jint,
            ];
            let _ = env.set_int_array_region(&out, 0, &vals);
        }
        Err(_) => {
            let vals: [jint; 6] = [0, 0, 0, 0, 0, 0];
            let _ = env.set_int_array_region(&out, 0, &vals);
        }
    }
    out.into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_tvclean_core_adb_RustCoreBridge_nativeClassifyPackageRisk<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    package_name: JString<'local>,
    apk_path: JString<'local>,
    is_disabled: jboolean,
) -> jint {
    let pkg: String = env
        .get_string(&package_name)
        .map(|s| s.into())
        .unwrap_or_default();
    let path: String = env
        .get_string(&apk_path)
        .map(|s| s.into())
        .unwrap_or_default();
    classify(&pkg, &path, is_disabled != 0).risk as jint
}
