//! Why something did not work, in words for the log. Java never sees a Rust error or panic: it gets
//! a harmless answer and can ask for the reason with `lastError`.

use std::any::Any;
use std::cell::RefCell;
use std::fmt;

#[derive(Debug)]
pub struct Failure(String);

impl Failure {
    pub fn new(reason: impl Into<String>) -> Self {
        Self(reason.into())
    }

    pub fn file(path: &str, error: std::io::Error) -> Self {
        Self(format!("{path}: {error}"))
    }

    pub fn panic(payload: &(dyn Any + Send)) -> Self {
        let text = payload
            .downcast_ref::<&str>()
            .map(|text| text.to_string())
            .or_else(|| payload.downcast_ref::<String>().cloned())
            .unwrap_or_else(|| "no reason given".to_string());
        Self(format!("the engine stopped: {text}"))
    }
}

impl fmt::Display for Failure {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str(&self.0)
    }
}

impl From<jni::errors::Error> for Failure {
    fn from(error: jni::errors::Error) -> Self {
        Self(format!("jni: {error}"))
    }
}

thread_local! {
    static LAST: RefCell<String> = const { RefCell::new(String::new()) };
}

/// Keeps the reason for the thread that made the call, until its next failure.
pub fn remember(failure: &Failure) {
    LAST.with_borrow_mut(|last| *last = failure.to_string());
}

/// The last reason on this thread, once; empty when nothing went wrong since.
pub fn take_last() -> String {
    LAST.with_borrow_mut(std::mem::take)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_reason_is_given_once() {
        remember(&Failure::new("first"));
        remember(&Failure::new("second"));
        assert_eq!(take_last(), "second");
        assert_eq!(take_last(), "");
    }

    #[test]
    fn a_panic_keeps_its_words() {
        let caught = std::panic::catch_unwind(|| panic!("index {}", 7)).unwrap_err();
        assert_eq!(Failure::panic(&*caught).to_string(), "the engine stopped: index 7");
        let caught = std::panic::catch_unwind(|| std::panic::panic_any(7)).unwrap_err();
        assert_eq!(Failure::panic(&*caught).to_string(), "the engine stopped: no reason given");
    }
}
