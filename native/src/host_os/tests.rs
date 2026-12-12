use super::*;

#[test]
fn recognizes_linux_release_ids_and_other_kernels() {
    for (output, expected) in [
        ("Linux\nID=arch\n", "arch"),
        (
            "Linux\r\nID=\"openSUSE-Tumbleweed\"\r\n",
            "opensuse-tumbleweed",
        ),
        ("Linux\nID='ubuntu'\n", "ubuntu"),
        ("Linux\n", "linux"),
        ("Linux\nID=$(echo unsafe)", "linux"),
        ("Darwin\n", "macos"),
        ("FreeBSD\n", "freebsd"),
    ] {
        assert_eq!(parse(output).as_deref(), Some(expected));
    }
    assert_eq!(parse(""), None);
    assert_eq!(parse("banner\nLinux\nID=arch"), None);
}

#[cfg(target_os = "linux")]
#[test]
fn probe_reads_the_id_without_executing_the_release_file() -> std::io::Result<()> {
    let dir = tempfile::tempdir()?;
    std::fs::write(
        dir.path().join("os-release"),
        "ID_LIKE=debian\nNAME=$(echo unexpected)\nexit 1\nID=\"kali\"",
    )?;
    let script = SCRIPT.replace("/etc/os-release", "./os-release");
    let output = std::process::Command::new("/bin/sh")
        .current_dir(dir.path())
        .args(["-c", &script])
        .output()?;
    assert!(output.status.success());
    assert_eq!(output.stdout, b"Linux\nID=\"kali\"\n");
    Ok(())
}
