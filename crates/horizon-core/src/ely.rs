//! Ely.by in place of Mojang's services (this fork signs in with Ely.by only).
//!
//! Every part of Horizon that talks to the account services finds its endpoints in a services
//! discovery document (`HORIZON_API_DISCOVERY`, authlib's discovery host). Ely.by publishes no
//! such document, so its endpoints are built in: [`DISCOVERY_URL`] is the default discovery
//! "URL", and [`builtin_discovery`] answers it without a request. Setting `HORIZON_API_DISCOVERY`
//! to a real document still works as before.
//!
//! Endpoints: https://docs.ely.by/en/minecraft-auth.html (session) and the authlib-injector
//! adapter at https://authserver.ely.by/api/authlib-injector (chat certificates).

/// The default discovery "URL": not fetched, [`builtin_discovery`] answers it.
pub const DISCOVERY_URL: &str = "ely:builtin-discovery";

/// Ely.by's auth server.
pub const AUTH_SERVER: &str = "https://authserver.ely.by";

/// Where Ely.by publishes its texture-signing key (`signaturePublickey`, PEM).
pub const AUTHLIB_INJECTOR_META: &str = "https://authserver.ely.by/api/authlib-injector";

/// The discovery document for Ely.by, in the shape of Mojang's.
pub const DISCOVERY_DOC: &str = r#"{
  "discovery": {
    "session": {
      "endpoints": {
        "join": { "uri": "https://authserver.ely.by/session/join" },
        "verify": { "uri": "https://authserver.ely.by/session/hasJoined" },
        "getProfileById": { "uri": "https://authserver.ely.by/session/profile/{profileId}" }
      }
    },
    "profiles": {
      "endpoints": {
        "getByName": { "uri": "https://authserver.ely.by/api/users/profiles/minecraft/{name}" },
        "getTexture": {
          "uri": "http://ely.by/storage/{textureId}",
          "validUris": [
            "http://ely.by/{textureId}",
            "https://ely.by/{textureId}",
            "http://skinsystem.ely.by/{textureId}",
            "https://skinsystem.ely.by/{textureId}",
            "http://textures.minecraft.net/texture/{textureId}",
            "https://textures.minecraft.net/texture/{textureId}"
          ]
        }
      }
    },
    "player": {
      "endpoints": {
        "getCertificates": { "uri": "https://authserver.ely.by/api/authlib-injector/minecraftservices/player/certificates" }
      }
    }
  }
}"#;

/// The built-in document when `url` is [`DISCOVERY_URL`]; None for a real URL, to fetch.
pub fn builtin_discovery(url: &str) -> Option<&'static str> {
    (url == DISCOVERY_URL).then_some(DISCOVERY_DOC)
}

/// The base64 DER inside a PEM public key (`-----BEGIN PUBLIC KEY-----` lines dropped), as
/// Mojang's `getPublicKeys` gives its keys.
pub fn pem_body(pem: &str) -> String {
    pem.lines()
        .map(str::trim)
        .filter(|l| !l.is_empty() && !l.starts_with("-----"))
        .collect()
}

#[cfg(test)]
mod tests {
    #[test]
    fn the_builtin_document_is_json_with_the_session_endpoints() {
        let doc: serde_json::Value = serde_json::from_str(super::DISCOVERY_DOC).unwrap();
        for e in ["join", "verify", "getProfileById"] {
            assert!(doc.pointer(&format!("/discovery/session/endpoints/{e}/uri")).is_some());
        }
        assert!(super::builtin_discovery(super::DISCOVERY_URL).is_some());
        assert!(super::builtin_discovery("https://example.com").is_none());
    }

    #[test]
    fn pem_body_keeps_only_the_base64() {
        let pem = "-----BEGIN PUBLIC KEY-----\nAAA\nBBB\n-----END PUBLIC KEY-----\n";
        assert_eq!(super::pem_body(pem), "AAABBB");
    }
}
