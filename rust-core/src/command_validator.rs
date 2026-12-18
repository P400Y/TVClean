use crate::package_classifier::{classify, PackageRisk};

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ValidatedCommand {
    pub command: String,
    pub explanation: String,
    pub reversible_note: Option<String>,
}

pub fn validate_package_name(raw: &str) -> Result<String, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.len() > 180 {
        return Err("Invalid Android package name".to_string());
    }
    let segments: Vec<&str> = trimmed.split('.').collect();
    if segments.len() < 2 {
        return Err("Invalid Android package name".to_string());
    }
    let first = segments[0];
    if !first
        .chars()
        .next()
        .map(|c| c.is_ascii_alphabetic())
        .unwrap_or(false)
        || !first.chars().all(|c| c.is_ascii_alphanumeric() || c == '_')
    {
        return Err("Invalid Android package name".to_string());
    }
    for seg in &segments[1..] {
        if seg.is_empty() || !seg.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
            return Err("Invalid Android package name".to_string());
        }
    }
    Ok(trimmed.to_string())
}

pub fn validate_dns_hostname(raw: &str) -> Result<String, String> {
    let host = raw.trim();
    if host.is_empty() || host.len() > 253 || !host.contains('.') {
        return Err("Invalid Private DNS hostname (example: dns.adguard-dns.com).".to_string());
    }
    let valid_labels = host.split('.').all(|label| {
        !label.is_empty()
            && label.len() <= 63
            && !label.starts_with('-')
            && !label.ends_with('-')
            && label.chars().all(|c| c.is_ascii_alphanumeric() || c == '-')
    });
    if valid_labels {
        Ok(host.to_string())
    } else {
        Err("Invalid Private DNS hostname (example: dns.adguard-dns.com).".to_string())
    }
}

pub fn validate_host(raw: &str) -> Result<String, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.len() > 253 {
        return Err("Enter a valid TV IPv4 address (e.g. 192.168.1.45).".to_string());
    }
    if trimmed.parse::<std::net::Ipv4Addr>().is_ok() {
        return Ok(trimmed.to_string());
    }
    let valid_hostname = trimmed.split('.').all(|label| {
        !label.is_empty()
            && label.len() <= 63
            && !label.starts_with('-')
            && !label.ends_with('-')
            && label.chars().all(|c| c.is_ascii_alphanumeric() || c == '-')
    });
    if valid_hostname {
        Ok(trimmed.to_string())
    } else {
        Err("Enter a valid TV IPv4 address (e.g. 192.168.1.45).".to_string())
    }
}

pub fn validate_port(port: u16) -> Result<u16, String> {
    if port >= 1 {
        Ok(port)
    } else {
        Err("Port must be between 1 and 65535.".to_string())
    }
}

pub fn validate_pairing_code(raw: &str) -> Result<String, String> {
    let trimmed = raw.trim();
    if trimmed.len() == 6 && trimmed.chars().all(|c| c.is_ascii_digit()) {
        Ok(trimmed.to_string())
    } else {
        Err("Wireless Debugging pairing code must be exactly 6 digits.".to_string())
    }
}

pub fn build_action_command(action: &str, arg0: &str, arg1: &str) -> Result<ValidatedCommand, String> {
    match action {
        "trim_caches" => Ok(ValidatedCommand {
            command: "pm trim-caches 999999999999".to_string(),
            explanation: "Reclaims safe temporary cache files without wiping any user data or logins (never uses pm clear).".to_string(),
            reversible_note: Some("Apps regenerate caches automatically on launch.".to_string()),
        }),
        "set_private_dns" => match arg0 {
            "off" | "opportunistic" => Ok(ValidatedCommand {
                command: format!("settings put global private_dns_mode {arg0}; settings delete global private_dns_specifier"),
                explanation: format!("Sets Private DNS mode to '{arg0}'."),
                reversible_note: Some("Restore anytime via 'Reset Private DNS to Automatic'.".to_string()),
            }),
            "hostname" => {
                let host = validate_dns_hostname(arg1)?;
                Ok(ValidatedCommand {
                    command: format!("settings put global private_dns_mode hostname; settings put global private_dns_specifier {host}"),
                    explanation: format!("Routes TV DNS queries over TLS (DoT) to {host} to filter supported ad/tracker domains."),
                    reversible_note: Some("Restore anytime via 'Reset Private DNS to Automatic'.".to_string()),
                })
            }
            _ => Err("Unsupported Private DNS mode".to_string()),
        },
        "set_limit_ad_tracking" => {
            let value = if arg0 == "true" || arg0 == "1" { 1 } else { 0 };
            Ok(ValidatedCommand {
                command: format!("settings put secure limit_ad_tracking {value}"),
                explanation: if value == 1 {
                    "Requests Android apps to limit personalised ad tracking."
                } else {
                    "Re-enables personalised ad tracking preference."
                }
                .to_string(),
                reversible_note: Some("Toggle back anytime in TVClean Remove Ads.".to_string()),
            })
        }
        "revert_all_ads" => Ok(ValidatedCommand {
            command: "settings put global private_dns_mode opportunistic; settings delete global private_dns_specifier; settings put secure limit_ad_tracking 0".to_string(),
            explanation: "Reverts both Private DNS and personalised ad tracking back to your television's original defaults.".to_string(),
            reversible_note: Some("Re-enable ad filtering anytime in Remove Ads.".to_string()),
        }),
        "disable_package" => {
            let pkg = validate_package_name(arg0)?;
            if classify(&pkg, "", false).risk == PackageRisk::SystemCritical {
                return Err(format!("Blocked: {pkg} is System Critical and protected from accidental removal."));
            }
            Ok(ValidatedCommand {
                command: format!("pm disable-user --user 0 {pkg}"),
                explanation: format!("Disables {pkg} for user 0 without deleting its APK or data."),
                reversible_note: Some(format!("Re-enable anytime via 'pm enable {pkg}'.")),
            })
        }
        "enable_package" => {
            let pkg = validate_package_name(arg0)?;
            Ok(ValidatedCommand {
                command: format!("pm enable {pkg}"),
                explanation: format!("Re-enables previously disabled package {pkg}."),
                reversible_note: None,
            })
        }
        "uninstall_package_user0" => {
            let pkg = validate_package_name(arg0)?;
            if classify(&pkg, "", false).risk == PackageRisk::SystemCritical {
                return Err(format!("Blocked: {pkg} is System Critical and protected from removal."));
            }
            Ok(ValidatedCommand {
                command: format!("pm uninstall -k --user 0 {pkg}"),
                explanation: format!("Removes {pkg} for user 0 while retaining markers (-k) for safe restoration."),
                reversible_note: Some(format!("Reinstall preinstalled packages via 'cmd package install-existing {pkg}'.")),
            })
        }
        "restore_existing_package" => {
            let pkg = validate_package_name(arg0)?;
            Ok(ValidatedCommand {
                command: format!("cmd package install-existing {pkg}"),
                explanation: format!("Reinstalls preinstalled system package {pkg} for user 0."),
                reversible_note: None,
            })
        }
        "open_play_store" => {
            let pkg = validate_package_name(arg0)?;
            Ok(ValidatedCommand {
                command: format!("am start -a android.intent.action.VIEW -d market://details?id={pkg}"),
                explanation: format!("Opens {pkg} on Google Play Store on your television."),
                reversible_note: None,
            })
        }
        "set_animation_scale" => {
            let scale: f32 = arg0
                .trim()
                .parse()
                .map_err(|_| "Allowed animation scales: 0.0, 0.5, 1.0".to_string())?;
            if (scale - 0.0).abs() > f32::EPSILON
                && (scale - 0.5).abs() > f32::EPSILON
                && (scale - 1.0).abs() > f32::EPSILON
            {
                return Err("Allowed animation scales: 0.0, 0.5, 1.0".to_string());
            }
            Ok(ValidatedCommand {
                command: format!("settings put global window_animation_scale {scale}; settings put global transition_animation_scale {scale}; settings put global animator_duration_scale {scale}"),
                explanation: format!("Sets TV UI animation duration scale to {scale}x."),
                reversible_note: Some("Restore 1.0x anytime in Performance.".to_string()),
            })
        }
        "set_tvclean_launcher" => Ok(ValidatedCommand {
            command: "cmd package set-home-activity com.tvclean.launcher/.TvLauncherActivity".to_string(),
            explanation: "Sets TVClean Launcher (com.tvclean.launcher) as the active Android TV Home screen.".to_string(),
            reversible_note: Some("Restore stock launcher anytime via TV Settings.".to_string()),
        }),
        "apply_launcher_theme" => {
            let preset = if matches!(arg0, "apple_tv" | "minimal_dock" | "one_ui_tv" | "grid_pro") {
                arg0
            } else {
                return Err("Unsupported launcher preset".to_string());
            };
            let (time_mode, weather) = arg1.split_once(',').unwrap_or(("auto", "clear"));
            if !matches!(time_mode, "auto" | "morning" | "afternoon" | "evening" | "night")
                || !matches!(weather, "clear" | "rain")
            {
                return Err("Invalid dynamic wallpaper setting".to_string());
            }
            Ok(ValidatedCommand {
                command: format!("am start -n com.tvclean.launcher/.TvLauncherActivity --es preset {preset} --es time_mode {time_mode} --es weather {weather}"),
                explanation: format!("Applies {preset} Home UI preset and dynamic wallpaper ({time_mode}, {weather})."),
                reversible_note: Some("Change preset or wallpaper anytime.".to_string()),
            })
        }
        "launch_tv_app" => {
            let pkg = validate_package_name(arg0)?;
            Ok(ValidatedCommand {
                command: format!("monkey -p {pkg} -c android.intent.category.LEANBACK_LAUNCHER 1 || monkey -p {pkg} -c android.intent.category.LAUNCHER 1"),
                explanation: format!("Opens {pkg} directly on your television."),
                reversible_note: None,
            })
        }
        "launch_tv_settings" => Ok(ValidatedCommand {
            command: "am start -a android.settings.SETTINGS".to_string(),
            explanation: "Opens native Android TV Settings on your television.".to_string(),
            reversible_note: None,
        }),
        _ => Err(format!("Unsupported action: {action}")),
    }
}
