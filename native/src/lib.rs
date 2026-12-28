use jni::{JNIEnv, objects::{JClass, JString}, sys::{jint,jstring}};
use std::{fs::File, io::{self, Read}, path::Path};

fn identify(header: &[u8], length: u64, ds: bool) -> io::Result<String> {
    let offset = if ds { 12 } else { 172 };
    let code = header.get(offset..offset+4).ok_or_else(|| io::Error::new(io::ErrorKind::UnexpectedEof, "short ROM header"))?;
    let allowed: &[[u8;4]] = if ds {
        &[*b"IRBO", *b"IRAO", *b"IREO", *b"IRDO", *b"IPKE", *b"IPGE", *b"CPUE"]
    } else {
        &[*b"BPEE", *b"AXVE", *b"AXPE", *b"BPRE", *b"BPGE"]
    };
    if !allowed.iter().any(|id| code == id) {
        return Err(io::Error::new(io::ErrorKind::InvalidData, "unexpected game code"));
    }
    Ok(format!("{} | {} bytes | header matched; runtime not validated",
        String::from_utf8_lossy(code), length))
}
fn inspect(path: &Path) -> io::Result<String> {
    let ds = match path.extension().and_then(|x|x.to_str()).map(str::to_ascii_lowercase).as_deref() {
        Some("nds") => true,
        Some("gba") => false,
        _ => return Err(io::Error::new(io::ErrorKind::InvalidInput, "unsupported extension"))
    };
    let mut file = File::open(path)?;
    let len = file.metadata()?.len();
    let mut header = [0u8; 192];
    file.read_exact(&mut header)?;
    identify(&header, len, ds)
}
#[no_mangle]
pub extern "system" fn Java_io_github_extremestonegg_cobbleverse_NativeBridge_abiVersion(
    _env: JNIEnv, _class: JClass
) -> jint { 1 }

#[no_mangle]
pub extern "system" fn Java_io_github_extremestonegg_cobbleverse_NativeBridge_inspect(
    mut env: JNIEnv, _class: JClass, path: JString
) -> jstring {
    let result = match env.get_string(&path) {
        Ok(s) => {
            let name: String = s.into();
            inspect(Path::new(&name)).unwrap_or_else(|e| format!("ERROR: {e}"))
        }
        Err(_) => return std::ptr::null_mut(),
    };
    env.new_string(result).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn emerald() {
        let mut h = [0;192]; h[172..176].copy_from_slice(b"BPEE");
        assert!(identify(&h, 16*1024*1024, false).unwrap().starts_with("BPEE"));
    }
    #[test] fn gba_profiles() {
        for code in ["AXVE", "AXPE", "BPRE", "BPGE"] {
            let mut h = [0;192]; h[172..176].copy_from_slice(code.as_bytes());
            assert!(identify(&h, 16*1024*1024, false).unwrap().starts_with(code));
            assert!(identify(&h, 16*1024*1024, true).is_err());
        }
    }
    #[test] fn ds_profiles() {
        for code in ["IRBO", "IRAO", "IREO", "IRDO", "IPKE", "IPGE", "CPUE"] {
            let mut h = [0;192]; h[12..16].copy_from_slice(code.as_bytes());
            assert!(identify(&h, 256*1024*1024, true).unwrap().starts_with(code));
            assert!(identify(&h, 256*1024*1024, false).is_err());
        }
    }
    #[test] fn wrong_game() { assert!(identify(&[0;192], 192, false).is_err()); }
    #[test] fn truncated() { assert!(identify(&[0;12], 12, true).is_err()); }
}
