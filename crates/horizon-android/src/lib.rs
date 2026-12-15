//! Always and Forever on Android: the library Android's NativeActivity loads.
//!
//! The phone's launcher screen (packaging/android/java, `LauncherActivity`) signs in with Ely.by,
//! writes the session file and `launch-args.txt` into the app's own storage, and opens
//! `GameActivity`, a NativeActivity whose `android_main` is here. It reads the arguments, points
//! the game at the app's folders, sends the game's output to `last-run.log` (the launcher shows
//! it after a crash), and runs the game on a thread with the stack the game needs.
#![cfg(target_os = "android")]

use std::ffi::OsString;
use std::path::{Path, PathBuf};
use winit::platform::android::activity::AndroidApp;

/// Written by the launcher screen: one argument per line.
const LAUNCH_ARGS: &str = "launch-args.txt";
/// The game's standard output and error, kept for the launcher screen.
const LAST_RUN_LOG: &str = "last-run.log";
/// Written when the game panics; the launcher screen shows it and deletes it.
const CRASH_NOTE: &str = "crash.txt";

/// android-activity calls it on the game's thread.
#[unsafe(no_mangle)]
fn android_main(app: AndroidApp) {
    let private = app
        .internal_data_path()
        .unwrap_or_else(|| PathBuf::from("/data/local/tmp/always-and-forever"));
    let _ = std::fs::create_dir_all(&private);
    redirect_output(&private.join(LAST_RUN_LOG));
    let crash = private.join(CRASH_NOTE);
    std::panic::set_hook(Box::new(move |info| {
        let text = format!("{info}\n\n{}", std::backtrace::Backtrace::force_capture());
        eprintln!("Always and Forever crashed: {text}");
        let _ = std::fs::write(&crash, text);
    }));

    let args = launch_args(&private);
    let game = private.join("game");
    let home = private.join("home");
    let _ = std::fs::create_dir_all(&game);
    let _ = std::fs::create_dir_all(&home);
    // SAFETY: no other thread of ours runs yet; the game reads these afterwards.
    unsafe {
        std::env::set_var("HORIZON_HOME", &home);
        std::env::set_var("HORIZON_PRIVATE", &private);
        std::env::set_var("HORIZON_TELEMETRY_URL", "off");
        std::env::set_var("HORIZON_NO_DISCORD", "1");
    }
    if let Err(error) = std::env::set_current_dir(&game) {
        eprintln!(
            "Always and Forever: cannot enter {}: {error}",
            game.display()
        );
    }
    eprintln!("Always and Forever: starting with {args:?}");

    horizon_client::android_host::set_app(app);
    let stack = horizon_guest_stack::GUEST_STACK_BYTES + horizon_guest_stack::HOST_HEADROOM;
    let game_thread = std::thread::Builder::new()
        .name("main".into())
        .stack_size(stack)
        .spawn(move || horizon_game::main_with_args(args));
    match game_thread {
        Ok(handle) => {
            let _ = handle.join();
        }
        Err(error) => eprintln!("Always and Forever: the game thread did not start: {error}"),
    }
    // A finished game ends the process, so the next start is a fresh one (winit makes one event
    // loop per process). `_exit`, not `process::exit`: exit's thread-local destructors would detach
    // this thread from Java while android-activity still holds it attached, which jni turns into a
    // panic (the "left: 2, right: 0" crash on closing).
    use std::io::Write;
    let _ = std::io::stdout().flush();
    let _ = std::io::stderr().flush();
    // SAFETY: ends the process at once; nothing of ours needs to run after this.
    unsafe { libc::_exit(0) }
}

/// The launcher screen's arguments, or the folders alone when it wrote none.
fn launch_args(private: &Path) -> Vec<OsString> {
    let text = std::fs::read_to_string(private.join(LAUNCH_ARGS)).unwrap_or_default();
    let mut args: Vec<OsString> = text
        .lines()
        .map(str::trim_end)
        .filter(|line| !line.is_empty())
        .map(OsString::from)
        .collect();
    if !args.iter().any(|a| a == "--resources") {
        args.push("--resources".into());
        args.push(private.join("resources").into_os_string());
    }
    if !args.iter().any(|a| a == "--game-dir") {
        args.push("--game-dir".into());
        args.push(private.join("game").into_os_string());
    }
    if !args.iter().any(|a| a == "--fullscreen") {
        args.push("--fullscreen".into());
    }
    args
}

/// Sends standard output and error to `path`, replacing the last run's.
fn redirect_output(path: &Path) {
    use std::os::fd::AsRawFd;
    let Ok(file) = std::fs::File::create(path) else {
        return;
    };
    let fd = file.as_raw_fd();
    // SAFETY: dup2 onto the standard descriptors; `file` stays open until both are duplicated.
    unsafe {
        libc::dup2(fd, libc::STDOUT_FILENO);
        libc::dup2(fd, libc::STDERR_FILENO);
    }
}
