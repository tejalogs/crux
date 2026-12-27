//! Brave's ad-block engine for Crux's own browser, as native methods of
//! `org.crux.data.adblock.AdblockNative`.
//!
//! This file is only the doorway: it turns Java's values into Rust's and back. Every method runs
//! inside [`answer`], so whatever goes wrong Java gets a harmless value (0, false, null) and the
//! page loads as if there were no blocker.

mod engine;
mod failure;
mod prepare;
mod registry;
mod resources;
mod stand_ins;
mod style;

use engine::{ListFile, PageEngine, Question};
use failure::Failure;
use jni::objects::{JBooleanArray, JByteArray, JObject, JObjectArray, JString};
use jni::sys::{jboolean, jint, jlong};
use jni::{Env, EnvUnowned, Outcome};
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::sync::Arc;

/// Answers of `check`. Kotlin's `AdblockNative` has the same numbers.
const LET_THROUGH: jint = 0;
const BLOCK: jint = 1;
/// No such engine: it was replaced a moment ago, so the caller asks the new one.
const GONE: jint = 2;
/// The check failed inside the engine, which must not be used again: its lock stays broken.
const BROKEN: jint = 3;

/// Runs one call from Java. On any error or panic it returns [`harmless`], clears an exception Java
/// may have raised on the way, and keeps the reason for `lastError`.
fn answer<'local, T>(
    env: &mut EnvUnowned<'local>,
    harmless: T,
    work: impl FnOnce(&mut Env<'local>) -> Result<T, Failure>,
) -> T {
    let outcome = catch_unwind(AssertUnwindSafe(|| {
        env.with_env(|env| {
            let result = catch_unwind(AssertUnwindSafe(|| work(env)));
            if !matches!(result, Ok(Ok(_))) {
                env.exception_clear();
            }
            result.unwrap_or_else(|panic| Err(Failure::panic(&*panic)))
        })
        .into_outcome()
    }));
    let failure = match outcome {
        Ok(Outcome::Ok(value)) => return value,
        Ok(Outcome::Err(failure)) => failure,
        Ok(Outcome::Panic(panic)) | Err(panic) => Failure::panic(&*panic),
    };
    failure::remember(&failure);
    harmless
}

fn engine(number: jlong) -> Result<Arc<PageEngine>, Failure> {
    registry::find(number).ok_or_else(|| Failure::new("there is no such engine"))
}

fn text(env: &Env<'_>, value: &JString<'_>) -> Result<String, Failure> {
    Ok(value.try_to_string(env)?)
}

/// The names in [joined], one per line: class names hold no line breaks, and an id with one could
/// not be named by any rule.
fn names(joined: &str) -> impl Iterator<Item = &str> {
    joined.split('\n').filter(|name| !name.is_empty())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_crux_data_adblock_AdblockNative_version<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
) -> JString<'local> {
    answer(&mut env, JString::null(), |env| {
        Ok(JString::from_str(env, engine::version())?)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_crux_data_adblock_AdblockNative_lastError<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
) -> JString<'local> {
    answer(&mut env, JString::null(), |env| {
        Ok(JString::from_str(env, failure::take_last())?)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_crux_data_adblock_AdblockNative_build<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    paths: JObjectArray<'local, JString<'local>>,
    trusted: JBooleanArray<'local>,
    scriptlets: JByteArray<'local>,
) -> jlong {
    answer(&mut env, 0, |env| {
        let count = paths.len(env)?;
        let mut trust: Vec<jboolean> = vec![Default::default(); trusted.len(env)?];
        trusted.get_region(env, 0, &mut trust)?;
        if trust.len() != count {
            return Err(Failure::new("every list needs a trusted flag"));
        }
        let mut lists = Vec::with_capacity(count);
        for (index, trusted) in trust.into_iter().enumerate() {
            let path = paths.get_element(env, index)?;
            lists.push(ListFile {
                path: text(env, &path)?,
                trusted,
            });
        }
        let resources = resources::read(&env.convert_byte_array(&scriptlets)?)?;
        Ok(registry::add(PageEngine::build(&lists, resources)?))
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_crux_data_adblock_AdblockNative_load<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    path: JString<'local>,
    scriptlets: JByteArray<'local>,
) -> jlong {
    answer(&mut env, 0, |env| {
        let resources = resources::read(&env.convert_byte_array(&scriptlets)?)?;
        Ok(registry::add(PageEngine::load(&text(env, &path)?, resources)?))
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_crux_data_adblock_AdblockNative_save<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    number: jlong,
    path: JString<'local>,
) -> jboolean {
    answer(&mut env, false, |env| {
        engine(number)?.save(&text(env, &path)?)?;
        Ok(true)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_crux_data_adblock_AdblockNative_drop<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    number: jlong,
) {
    answer(&mut env, (), |_| {
        registry::drop_engine(number);
        Ok(())
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_crux_data_adblock_AdblockNative_check<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    number: jlong,
    url: JString<'local>,
    page: JString<'local>,
    kinds: JString<'local>,
    method: JString<'local>,
) -> jint {
    answer(&mut env, BROKEN, |env| {
        let Some(engine) = registry::find(number) else {
            return Ok(GONE);
        };
        let kinds = text(env, &kinds)?;
        let blocked = engine.blocks(&Question {
            url: &text(env, &url)?,
            page: &text(env, &page)?,
            kinds: &names(&kinds).collect::<Vec<_>>(),
            method: &text(env, &method)?,
        });
        Ok(if blocked { BLOCK } else { LET_THROUGH })
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_crux_data_adblock_AdblockNative_standIn<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    number: jlong,
    url: JString<'local>,
    page: JString<'local>,
    kinds: JString<'local>,
    method: JString<'local>,
) -> JString<'local> {
    answer(&mut env, JString::null(), |env| {
        let engine = engine(number)?;
        let kinds = text(env, &kinds)?;
        let found = engine.stand_in(&Question {
            url: &text(env, &url)?,
            page: &text(env, &page)?,
            kinds: &names(&kinds).collect::<Vec<_>>(),
            method: &text(env, &method)?,
        });
        match found {
            Some(address) => Ok(JString::from_str(env, address)?),
            None => Ok(JString::null()),
        }
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_crux_data_adblock_AdblockNative_cosmetics<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    number: jlong,
    page: JString<'local>,
) -> JObjectArray<'local, JString<'local>> {
    answer(&mut env, JObjectArray::<JString>::null(), |env| {
        let found = engine(number)?.cosmetics(&text(env, &page)?);
        let parts = [
            found.css,
            found.script,
            found.exceptions.join("\n"),
            if found.skip_general { "1" } else { "" }.to_string(),
        ];
        let empty = JString::from_str(env, "")?;
        let array = JObjectArray::<JString>::new(env, parts.len(), &empty)?;
        for (index, part) in parts.iter().enumerate() {
            if !part.is_empty() {
                let value = JString::from_str(env, part)?;
                array.set_element(env, index, &value)?;
            }
        }
        Ok(array)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_crux_data_adblock_AdblockNative_moreCss<'local>(
    mut env: EnvUnowned<'local>,
    _this: JObject<'local>,
    number: jlong,
    classes: JString<'local>,
    ids: JString<'local>,
    exceptions: JString<'local>,
) -> JString<'local> {
    answer(&mut env, JString::null(), |env| {
        let engine = engine(number)?;
        let (classes, ids) = (text(env, &classes)?, text(env, &ids)?);
        let exceptions = text(env, &exceptions)?;
        let css = engine.more_css(names(&classes), names(&ids), names(&exceptions));
        Ok(JString::from_str(env, css)?)
    })
}
