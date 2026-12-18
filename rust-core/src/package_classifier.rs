#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PackageOrigin {
    SystemCore,
    Manufacturer,
    ThirdParty,
}

impl PackageOrigin {
    pub fn as_str(self) -> &'static str {
        match self {
            PackageOrigin::SystemCore => "SYSTEM_CORE",
            PackageOrigin::Manufacturer => "MANUFACTURER",
            PackageOrigin::ThirdParty => "THIRD_PARTY",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord)]
pub enum PackageRisk {
    SafeToReview = 0,
    Caution = 1,
    SystemCritical = 2,
}

impl PackageRisk {
    pub fn as_str(self) -> &'static str {
        match self {
            PackageRisk::SafeToReview => "SAFE_TO_REVIEW",
            PackageRisk::Caution => "CAUTION",
            PackageRisk::SystemCritical => "SYSTEM_CRITICAL",
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ClassifiedPackage {
    pub package_name: String,
    pub display_name: String,
    pub apk_path: String,
    pub origin: PackageOrigin,
    pub risk: PackageRisk,
    pub is_disabled: bool,
    pub advisory: &'static str,
}

const CRITICAL_PREFIXES: &[&str] = &[
    "android",
    "com.android.systemui",
    "com.android.settings",
    "com.android.tv.settings",
    "com.android.tv",
    "com.android.tv.provision",
    "com.android.providers.",
    "com.android.inputmethod",
    "com.android.bluetooth",
    "com.android.networkstack",
    "com.android.wifi",
    "com.android.captiveportallogin",
    "com.android.permissioncontroller",
    "com.android.packageinstaller",
    "com.android.shell",
    "com.android.se",
    "com.android.keychain",
    "com.android.certinstaller",
    "com.android.webview",
    "com.android.documentsui",
    "com.android.externalstorage",
    "com.android.localtransport",
    "com.android.dynsystem",
    "com.android.vpndialogs",
    "com.android.server.telecom",
    "com.google.android.gms",
    "com.google.android.gsf",
    "com.google.android.webview",
    "com.google.android.permissioncontroller",
    "com.google.android.packageinstaller",
    "com.google.android.inputmethod",
    "com.google.android.tv.remote.service",
    "com.google.android.ext.services",
    "com.google.android.ext.shared",
    "com.google.android.onetimeinitializer",
    "com.google.android.partnersetup",
    "com.google.android.configupdater",
];

const CRITICAL_HARDWARE_KEYWORDS: &[&str] = &[
    "widevine", "drm", "mediatek", "amlogic", "realtek", "qualcomm", "broadcom",
    "bluetooth", "wifi", "network", "hdmi", "cec", "remote", "audio", "display",
    "hardware", "hal",
];

const CAUTION_PACKAGES: &[&str] = &[
    "com.google.android.tvlauncher",
    "com.google.android.apps.tv.launcherx",
    "com.google.android.katniss",
    "com.google.android.tts",
    "com.android.vending",
    "com.google.android.backdrop",
    "com.google.android.sss.authbridge",
];

fn lookup_friendly_bloatware(package_name: &str) -> Option<&'static str> {
    match package_name {
        "com.google.android.videos" => Some("Google Play Movies & TV (Legacy)"),
        "com.google.android.music" => Some("Google Play Music (Deprecated)"),
        "com.google.android.youtube.tvmusic" => Some("YouTube Music TV"),
        "com.amazon.amazonvideo.livingroom" => Some("Prime Video Preload"),
        "com.netflix.ninja" => Some("Netflix Preload"),
        "com.disney.disneyplus" => Some("Disney+ Preload"),
        "com.android.tv.feedback" => Some("TV Feedback Reporter"),
        "com.google.android.feedback" => Some("Google Feedback Agent"),
        "com.google.android.marvin.talkback" => Some("Accessibility TalkBack (Only remove if unused)"),
        "com.tcl.partnercustomizer" => Some("TCL Partner Promo Service"),
        "com.sony.dtv.promotions" => Some("Sony Promotions Overlay"),
        "com.xiaomi.mitv.shop" => Some("Xiaomi TV Store"),
        _ => None,
    }
}

fn derive_friendly_name(pkg: &str) -> String {
    let segment = pkg.rsplit('.').next().filter(|s| !s.is_empty()).unwrap_or(pkg);
    let mut chars = segment.chars();
    match chars.next() {
        Some(first) => first.to_uppercase().collect::<String>() + chars.as_str(),
        None => pkg.to_string(),
    }
}

#[inline]
pub fn classify(package_name: &str, apk_path: &str, is_disabled: bool) -> ClassifiedPackage {
    let is_system_path = apk_path.starts_with("/system/")
        || apk_path.starts_with("/vendor/")
        || apk_path.starts_with("/product/")
        || apk_path.starts_with("/system_ext/");

    let origin = if package_name == "android" || package_name.starts_with("com.android.") {
        PackageOrigin::SystemCore
    } else if is_system_path {
        PackageOrigin::Manufacturer
    } else {
        PackageOrigin::ThirdParty
    };

    let pkg_lower = package_name.to_ascii_lowercase();

    let matches_critical_prefix = package_name == "android"
        || CRITICAL_PREFIXES.iter().any(|&prefix| {
            package_name == prefix || (prefix.ends_with('.') && package_name.starts_with(prefix))
        });

    let matches_critical_hw = is_system_path
        && CRITICAL_HARDWARE_KEYWORDS
            .iter()
            .any(|&kw| pkg_lower.contains(kw));

    let is_critical = matches_critical_prefix || matches_critical_hw;

    let risk = if is_critical {
        PackageRisk::SystemCritical
    } else if CAUTION_PACKAGES.contains(&package_name)
        || pkg_lower.contains("launcher")
        || pkg_lower.contains("tuner")
    {
        PackageRisk::Caution
    } else {
        PackageRisk::SafeToReview
    };

    let display_name = lookup_friendly_bloatware(package_name)
        .map(|s| s.to_string())
        .unwrap_or_else(|| derive_friendly_name(package_name));

    let advisory = match risk {
        PackageRisk::SystemCritical => {
            "Protected core OS, networking, security, or input component. Removal is blocked to prevent breaking your TV."
        }
        PackageRisk::Caution => {
            "Affects TV launcher, voice assistant, CEC/HDMI inputs, or Play Store. Review carefully and verify a fallback launcher before disabling."
        }
        PackageRisk::SafeToReview => {
            "Optional preinstalled app, promotional service, or third-party application. Safe to disable or uninstall for user 0."
        }
    };

    ClassifiedPackage {
        package_name: package_name.to_string(),
        display_name,
        apk_path: apk_path.to_string(),
        origin,
        risk,
        is_disabled,
        advisory,
    }
}
