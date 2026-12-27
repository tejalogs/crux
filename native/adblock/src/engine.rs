//! One engine: Brave's rules, uBlock Origin's scriptlets, and what Crux's browser asks of them.

use crate::failure::Failure;
use crate::prepare::prepare;
use crate::stand_ins;
use crate::style::{action_sheet, hide_sheet};
use adblock::lists::{FilterSet, ParseOptions};
use adblock::request::Request;
use adblock::resources::{PermissionMask, Resource};
use adblock::Engine;
use std::collections::HashSet;
use std::fs;
use std::path::Path;

/// The engine crate's version. A test compares it with Cargo.lock.
pub const ENGINE_VERSION: &str = "0.14.0";

/// What a list must be allowed to use a scriptlet named `trusted-…`: only uBlock Origin's own lists
/// have it, as in uBlock Origin. The resources from Kotlin carry the same number.
const TRUSTED: PermissionMask = PermissionMask::from_bits(1);

/// One filter list on disk.
pub struct ListFile {
    pub path: String,
    pub trusted: bool,
}

/// One request to judge, as far as Android tells about it.
pub struct Question<'a> {
    pub url: &'a str,
    /// The page the request belongs to.
    pub page: &'a str,
    /// What it may be for, best guess first, in the engine's own words.
    pub kinds: &'a [&'a str],
    /// GET, POST and so on. Empty when not known: then no rule that names a method fits.
    pub method: &'a str,
}

/// What a page gets before its own code runs. The Kotlin side has the same four fields.
#[derive(Debug, Default, PartialEq)]
pub struct Cosmetics {
    pub css: String,
    pub script: String,
    pub exceptions: Vec<String>,
    pub skip_general: bool,
}

pub struct PageEngine {
    engine: Engine,
}

impl PageEngine {
    /// Reads every list and builds one engine from them. A list that cannot be read fails the whole
    /// build: without, say, the list of exceptions the others would block too much.
    pub fn build(lists: &[ListFile], resources: Vec<Resource>) -> Result<Self, Failure> {
        let mut set = FilterSet::new(false);
        for list in lists {
            let bytes = fs::read(&list.path).map_err(|error| Failure::file(&list.path, error))?;
            let options = ParseOptions {
                permissions: if list.trusted { TRUSTED } else { PermissionMask::default() },
                ..ParseOptions::default()
            };
            set.add_filter_list(prepare(&String::from_utf8_lossy(&bytes)), options);
        }
        Ok(Self::with_resources(Engine::new_with_filter_set(set), resources))
    }

    /// Loads an engine written by [`PageEngine::save`]. The scriptlets are not in the file, so they
    /// are given again. A file that is cut short, changed or from another version is an error.
    pub fn load(path: &str, resources: Vec<Resource>) -> Result<Self, Failure> {
        let bytes = fs::read(path).map_err(|error| Failure::file(path, error))?;
        let mut engine = Engine::default();
        engine
            .deserialize(&bytes)
            .map_err(|error| Failure::new(format!("the saved engine cannot be used: {error:?}")))?;
        Ok(Self::with_resources(engine, resources))
    }

    fn with_resources(mut engine: Engine, mut resources: Vec<Resource>) -> Self {
        resources.extend(stand_ins::all());
        engine.use_resources(resources);
        Self { engine }
    }

    /// Writes the engine next to its place first and then moves it there, so a phone that dies in
    /// the middle leaves the old file or none, never half of one.
    pub fn save(&self, path: &str) -> Result<(), Failure> {
        let unfinished = format!("{path}.part");
        fs::write(&unfinished, self.engine.serialize()).map_err(|error| Failure::file(&unfinished, error))?;
        fs::rename(&unfinished, Path::new(path)).map_err(|error| Failure::file(path, error))
    }

    /// Whether to block a request.
    ///
    /// The WebView does not say what a request is for, so there can be two guesses, for example
    /// script and fetch. The request is blocked when a rule matches either guess, unless an exception
    /// matches either guess too. Exceptions win across guesses because each was written after a page
    /// broke: letting one advert through is a smaller fault than breaking a page. Rules marked
    /// `$important` stand above every exception, as in uBlock Origin.
    pub fn blocks(&self, question: &Question) -> bool {
        let several = question.kinds.len() > 1;
        let mut matched = false;
        let mut excepted = false;
        for kind in question.kinds {
            // An address the engine cannot read is let through.
            let Some(request) = request(question, kind) else {
                return false;
            };
            // With one guess the engine looks for exceptions only when a rule matched, which is
            // faster. With two it must always look: the exception may fit the other guess.
            let result = self.engine.check_network_request_subset(&request, false, several);
            if result.important {
                return true;
            }
            matched |= result.filter.is_some();
            excepted |= result.exception.is_some();
        }
        matched && !excepted
    }

    /// What to answer a request that [`PageEngine::blocks`] stopped, when a rule names a stand-in for
    /// it: a `data:` address with the type and the body.
    pub fn stand_in(&self, question: &Question) -> Option<String> {
        question.kinds.iter().find_map(|kind| {
            let request = request(question, kind)?;
            self.engine.check_network_request(&request).redirect
        })
    }

    /// Everything to put into the page [page] before it is shown.
    pub fn cosmetics(&self, page: &str) -> Cosmetics {
        let found = self.engine.url_cosmetic_resources(page);
        let mut css = hide_sheet(found.hide_selectors.iter().map(String::as_str));
        css.push_str(&action_sheet(found.procedural_actions.iter().map(String::as_str)));
        let mut exceptions: Vec<String> = found.exceptions.into_iter().collect();
        exceptions.sort();
        Cosmetics {
            css,
            script: page_script(&found.injected_script),
            exceptions,
            skip_general: found.generichide,
        }
    }

    /// The general hiding rules for class names and ids seen on the page.
    pub fn more_css<'a>(
        &self,
        classes: impl IntoIterator<Item = &'a str>,
        ids: impl IntoIterator<Item = &'a str>,
        exceptions: impl IntoIterator<Item = &'a str>,
    ) -> String {
        let exceptions: HashSet<String> = exceptions.into_iter().map(str::to_string).collect();
        let selectors = self.engine.hidden_class_id_selectors(classes, ids, &exceptions);
        hide_sheet(selectors.iter().map(String::as_str))
    }
}

fn request(question: &Question, kind: &str) -> Option<Request> {
    Request::new(question.url, question.page, kind, question.method).ok()
}

/// The engine gives bare functions and calls, which would become names the page can see and change.
/// They go into a function of their own; `scriptletGlobals` is where uBlock Origin's code keeps what
/// its functions share, and it expects to find it there.
fn page_script(code: &str) -> String {
    if code.trim().is_empty() {
        return String::new();
    }
    format!("(function(){{\nconst scriptletGlobals={{}};\n{code}\n}})();")
}

/// The version of everything that decides what a saved engine holds.
pub fn version() -> String {
    format!("{ENGINE_VERSION}-{}", env!("CARGO_PKG_VERSION"))
}

#[cfg(test)]
#[path = "engine_tests.rs"]
mod tests;
