use tvclean_core::command_validator::build_action_command;
use tvclean_core::package_classifier::classify;

fn main() {
    let args: Vec<String> = std::env::args().collect();
    if args.len() < 2 {
        eprintln!("Usage: tvclean-cli <classify|validate> ...");
        std::process::exit(1);
    }

    match args[1].as_str() {
        "classify" if args.len() >= 3 => {
            let pkg = &args[2];
            let path = args.get(3).map(String::as_str).unwrap_or("");
            let res = classify(pkg, path, false);
            println!(
                "{} | {} | {} | {}",
                res.package_name,
                res.origin.as_str(),
                res.risk.as_str(),
                res.display_name
            );
        }
        "validate" if args.len() >= 3 => {
            let action = &args[2];
            let a0 = args.get(3).map(String::as_str).unwrap_or("");
            let a1 = args.get(4).map(String::as_str).unwrap_or("");
            match build_action_command(action, a0, a1) {
                Ok(cmd) => println!("OK: {}", cmd.command),
                Err(err) => {
                    eprintln!("BLOCKED: {err}");
                    std::process::exit(2);
                }
            }
        }
        _ => {
            eprintln!("Unknown arguments. Try: tvclean-cli classify com.android.systemui /system/priv-app/SystemUI/SystemUI.apk");
            std::process::exit(1);
        }
    }
}
