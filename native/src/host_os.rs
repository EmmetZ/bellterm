//! Best-effort icon hint from the final host, including Herdr relay targets.
use crate::ssh::{Collect, Remote};
use std::{sync::atomic::AtomicBool, time::Duration};

// Read only ID. Never source the remote file or evaluate its contents as shell.
const SCRIPT: &str = r#"system=$(uname -s) || exit 1
printf '%s\n' "$system"
if [ "$system" = Linux ]; then
    for file in /etc/os-release /usr/lib/os-release; do
        [ -r "$file" ] || continue
        while IFS= read -r line || [ -n "$line" ]; do
            case "$line" in ID=*) printf '%s\n' "$line"; break ;; esac
        done < "$file"
        break
    done
fi"#;

pub(crate) fn detect(remote: &Remote) -> Option<String> {
    let output = remote
        .run(
            format!("/bin/sh -c {}", herdr_client::shell_quote(SCRIPT)),
            Collect {
                timeout: Duration::from_secs(4),
                limit: 512,
                stderr: false,
            },
            &AtomicBool::new(false),
        )
        .ok()?;
    if output.exit_status != Some(0) {
        return None;
    }
    parse(std::str::from_utf8(&output.tail).ok()?)
}

fn parse(text: &str) -> Option<String> {
    let mut lines = text.lines();
    let kernel = lines.next()?;
    let os = match kernel {
        "Linux" => lines
            .next()
            .and_then(|line| line.strip_prefix("ID="))
            .map(|id| id.trim().trim_matches(['"', '\'']))
            .filter(|id| {
                !id.is_empty()
                    && id.len() <= 48
                    && id
                        .bytes()
                        .all(|c| c.is_ascii_alphanumeric() || b"._-".contains(&c))
            })
            .unwrap_or("linux"),
        "Darwin" => "macos",
        "FreeBSD" => "freebsd",
        "OpenBSD" => "openbsd",
        "SunOS" => "illumos",
        _ => return None,
    };
    Some(os.to_ascii_lowercase())
}

#[cfg(test)]
mod tests;
