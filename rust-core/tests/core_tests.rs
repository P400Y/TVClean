use tvclean_core::adb_protocol::{decode_header, encode_packet, A_OPEN, MAX_PAYLOAD};
use tvclean_core::command_validator::{build_action_command, validate_package_name};
use tvclean_core::package_classifier::{classify, PackageRisk};

#[test]
fn round_trip_adb_header() {
    let payload = b"shell:getprop ro.product.model\0";
    let packet = encode_packet(A_OPEN, 42, 0, payload).expect("encode");
    let header = decode_header(&packet[..24]).expect("decode");
    assert_eq!(header.command, A_OPEN);
    assert_eq!(header.arg0, 42);
    assert_eq!(header.length as usize, payload.len());
}

#[test]
fn rejects_oversized_payload_header() {
    let mut bad = [0u8; 24];
    bad[0..4].copy_from_slice(&A_OPEN.to_le_bytes());
    bad[12..16].copy_from_slice(&((MAX_PAYLOAD as u32) + 1).to_le_bytes());
    bad[20..24].copy_from_slice(&(!A_OPEN).to_le_bytes());
    assert!(decode_header(&bad).is_err());
}

#[test]
fn protects_system_critical_packages() {
    let sys = classify("com.android.systemui", "/system/priv-app/SystemUI.apk", false);
    assert_eq!(sys.risk, PackageRisk::SystemCritical);
    assert!(build_action_command("disable_package", "com.android.systemui", "").is_err());

    let hal = classify("com.vendor.hdmi.cec", "/vendor/app/HdmiCec.apk", false);
    assert_eq!(hal.risk, PackageRisk::SystemCritical);
}

#[test]
fn validates_package_names_and_never_uses_pm_clear() {
    assert!(validate_package_name("com.netflix.ninja").is_ok());
    assert!(validate_package_name("com.evil; rm -rf /").is_err());

    let trim = build_action_command("trim_caches", "", "").unwrap();
    assert!(!trim.command.contains("pm clear"));

    let revert = build_action_command("revert_all_ads", "", "").unwrap();
    assert!(revert.command.contains("opportunistic"));
}
