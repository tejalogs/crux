//! The scripts a list's rules can call for.

use crate::failure::Failure;
use adblock::resources::Resource;

/// uBlock Origin's scriptlets as Kotlin's `EngineScriptlets` writes them: the engine's own JSON.
/// No bytes at all means none.
pub fn read(json: &[u8]) -> Result<Vec<Resource>, Failure> {
    if json.is_empty() {
        return Ok(Vec::new());
    }
    serde_json::from_slice(json).map_err(|error| Failure::new(format!("the scriptlets cannot be read: {error}")))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_what_kotlin_writes() {
        let json = br#"[{"name":"set-constant.js","aliases":["set.js"],"kind":{"mime":"application/javascript"},
            "content":"ZnVuY3Rpb24gYSgpe30=","dependencies":["safe-self.fn"],"permission":1}]"#;
        let found = read(json).unwrap();
        assert_eq!(found.len(), 1);
        assert_eq!(found[0].name, "set-constant.js");
        assert_eq!(found[0].dependencies, ["safe-self.fn"]);
        assert_eq!(found[0].permission.to_bits(), 1);
    }

    #[test]
    fn nothing_is_fine_and_nonsense_is_an_error() {
        assert!(read(b"").unwrap().is_empty());
        assert!(read(b"[]").unwrap().is_empty());
        assert!(read(b"{").is_err());
        assert!(read(br#"[{"name":"x"}]"#).is_err());
    }
}
