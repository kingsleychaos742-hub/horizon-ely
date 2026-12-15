//! Always and Forever on Android: the one thing the game needs from the phone's activity, the
//! app handle winit's event loop is built on. Everywhere else the event loop is a plain one.
//!
//! The cdylib (`crates/horizon-android`) hands the app over in `android_main` before the game
//! starts; each window the game opens builds its event loop through [`new_event_loop`].

use winit::error::EventLoopError;
use winit::event_loop::EventLoop;

#[cfg(target_os = "android")]
static APP: std::sync::OnceLock<winit::platform::android::activity::AndroidApp> =
    std::sync::OnceLock::new();

/// Hands the activity to the game. Call it once, in `android_main`, before the game starts.
#[cfg(target_os = "android")]
pub fn set_app(app: winit::platform::android::activity::AndroidApp) {
    let _ = APP.set(app);
}

/// The activity `android_main` handed over.
#[cfg(target_os = "android")]
pub fn app() -> Option<winit::platform::android::activity::AndroidApp> {
    APP.get().cloned()
}

/// The event loop for a window: on Android it is built on the activity, elsewhere it is
/// `EventLoop::new()`.
pub fn new_event_loop() -> Result<EventLoop<()>, EventLoopError> {
    #[cfg(target_os = "android")]
    {
        use winit::platform::android::EventLoopBuilderExtAndroid;
        let mut builder = EventLoop::builder();
        if let Some(app) = app() {
            builder.with_android_app(app);
        }
        builder.build()
    }
    #[cfg(not(target_os = "android"))]
    {
        EventLoop::new()
    }
}
