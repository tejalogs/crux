//! The engines Java holds, by number.
//!
//! Java gets a number, never a pointer. A call takes its own share of the engine for as long as it
//! runs, so an engine can be dropped while other threads are still inside it: its memory goes when
//! the last of them is done. A number that was dropped, or never given out, simply finds nothing.

use crate::engine::PageEngine;
use std::collections::HashMap;
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Arc, LazyLock, PoisonError, RwLock};

static ENGINES: LazyLock<RwLock<HashMap<i64, Arc<PageEngine>>>> = LazyLock::new(Default::default);

/// Numbers start at 1 and are never used again; 0 means no engine.
static NEXT: AtomicI64 = AtomicI64::new(1);

pub fn add(engine: PageEngine) -> i64 {
    let number = NEXT.fetch_add(1, Ordering::Relaxed);
    ENGINES
        .write()
        .unwrap_or_else(PoisonError::into_inner)
        .insert(number, Arc::new(engine));
    number
}

pub fn find(number: i64) -> Option<Arc<PageEngine>> {
    ENGINES
        .read()
        .unwrap_or_else(PoisonError::into_inner)
        .get(&number)
        .cloned()
}

pub fn drop_engine(number: i64) {
    // Taken out first and freed after the lock is gone, so freeing never holds up a request.
    let engine = ENGINES
        .write()
        .unwrap_or_else(PoisonError::into_inner)
        .remove(&number);
    drop(engine);
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::engine::Question;

    fn empty() -> PageEngine {
        PageEngine::build(&[], Vec::new()).unwrap()
    }

    #[test]
    fn numbers_are_never_used_twice() {
        let first = add(empty());
        drop_engine(first);
        let second = add(empty());
        assert!(first > 0 && second > first);
        assert!(find(first).is_none());
        assert!(find(second).is_some());
        drop_engine(second);
        drop_engine(second);
        assert!(find(0).is_none());
    }

    #[test]
    fn a_call_that_is_running_keeps_its_engine() {
        let number = add(empty());
        let running = find(number).unwrap();
        drop_engine(number);
        assert!(find(number).is_none());
        assert_eq!(Arc::strong_count(&running), 1);
        let question = Question { url: "https://a.example/x.js", page: "https://b.example/", kinds: &["script"], method: "GET" };
        assert!(!running.blocks(&question));
    }
}
