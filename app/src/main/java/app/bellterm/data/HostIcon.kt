package app.bellterm.data

/** Stable os-release IDs and glyphs from the bundled Symbols Nerd Font. */
enum class HostIcon(val id: String, val label: String, val glyph: String) {
    Linux("linux", "Linux", "\uF31A"),
    Windows("windows", "Windows", "\uF17A"),
    Mac("macos", "macOS", "\uF302"),
    Ubuntu("ubuntu", "Ubuntu", "\uF31B"),
    Debian("debian", "Debian", "\uF306"),
    Arch("arch", "Arch Linux", "\uF303"),
    Fedora("fedora", "Fedora", "\uF30A"),
    CentOS("centos", "CentOS", "\uF304"),
    Alpine("alpine", "Alpine Linux", "\uF300"),
    Alma("almalinux", "AlmaLinux", "\uF31D"),
    Amazon("amzn", "Amazon Linux", "\uF270"),
    Aosc("aosc", "AOSC OS", "\uF301"),
    Archcraft("archcraft", "Archcraft", "\uF345"),
    ArchLabs("archlabs", "ArchLabs", "\uF31E"),
    Arco("arcolinux", "ArcoLinux", "\uF346"),
    Artix("artix", "Artix Linux", "\uF31F"),
    Big("biglinux", "BigLinux", "\uF347"),
    Cachy("cachyos", "CachyOS", "\uF385"),
    CoreOS("coreos", "CoreOS", "\uF305"),
    Crystal("crystal", "Crystal Linux", "\uF348"),
    Deepin("deepin", "Deepin · 深度", "\uF321"),
    Devuan("devuan", "Devuan", "\uF307"),
    Elementary("elementary", "elementary OS", "\uF309"),
    Endeavour("endeavouros", "EndeavourOS", "\uF322"),
    Garuda("garuda", "Garuda Linux", "\uF337"),
    Gentoo("gentoo", "Gentoo", "\uF30D"),
    Guix("guix", "GNU Guix", "\uF325"),
    Hyperbola("hyperbola", "Hyperbola", "\uF33A"),
    Kali("kali", "Kali Linux", "\uF327"),
    Neon("neon", "KDE neon", "\uF331"),
    Kubuntu("kubuntu", "Kubuntu", "\uF333"),
    Mint("linuxmint", "Linux Mint", "\uF30E"),
    LocOS("loc-os", "Loc-OS", "\uF349"),
    LXLE("lxle", "LXLE", "\uF33E"),
    Mageia("mageia", "Mageia", "\uF310"),
    Mandriva("mandriva", "Mandriva", "\uF311"),
    Manjaro("manjaro", "Manjaro", "\uF312"),
    MX("mx", "MX Linux", "\uF33F"),
    Nix("nixos", "NixOS", "\uF313"),
    Nobara("nobara", "Nobara", "\uF380"),
    Suse("opensuse", "openSUSE", "\uF314"),
    Leap("opensuse-leap", "openSUSE Leap", "\uF37E"),
    Tumbleweed("opensuse-tumbleweed", "openSUSE Tumbleweed", "\uF37D"),
    OpenWrt("openwrt", "OpenWrt", "\uF382"),
    Oracle("ol", "Oracle Linux", "\uE859"),
    Parabola("parabola", "Parabola", "\uF340"),
    Parrot("parrot", "Parrot OS", "\uF329"),
    Pop("pop", "Pop!_OS", "\uF32A"),
    Postmarket("postmarketos", "postmarketOS", "\uF374"),
    Proxmox("proxmox", "Proxmox VE", "\uE937"),
    Puppy("puppy", "Puppy Linux", "\uF341"),
    Qubes("qubes", "Qubes OS", "\uF342"),
    Raspberry("raspbian", "Raspberry Pi OS", "\uF315"),
    RedHat("rhel", "Red Hat Enterprise Linux", "\uF316"),
    Rocky("rocky", "Rocky Linux", "\uF32B"),
    Sabayon("sabayon", "Sabayon", "\uF317"),
    Slackware("slackware", "Slackware", "\uF318"),
    Solus("solus", "Solus", "\uF32D"),
    Sles("sles", "SUSE Linux Enterprise", "\uEF6D"),
    Tails("tails", "Tails", "\uF343"),
    Trisquel("trisquel", "Trisquel", "\uF344"),
    Budgie("ubuntu-budgie", "Ubuntu Budgie", "\uF320"),
    Vanilla("vanilla", "Vanilla OS", "\uF366"),
    Void("void", "Void Linux", "\uF32E"),
    Xero("xerolinux", "XeroLinux", "\uF34A"),
    Zorin("zorin", "Zorin OS", "\uF32F"),
    FreeBSD("freebsd", "FreeBSD", "\uF30C"),
    OpenBSD("openbsd", "OpenBSD", "\uF328"),
    Illumos("illumos", "illumos", "\uF326");

    companion object {
        private val byId = entries.associateBy { it.id }

        fun fromId(id: String): HostIcon? = byId[id]

        // Native only reports a distribution ID after the kernel identifies itself as Linux.
        fun detected(id: String): HostIcon = when (id) {
            "archlinux" -> Arch
            "centos-stream" -> CentOS
            "redhat" -> RedHat
            "opensuse-slowroll" -> Suse
            "suse" -> Suse
            "sled", "sles_sap" -> Sles
            "openmandriva" -> Mandriva
            "locos" -> LocOS
            "rockylinux" -> Rocky
            "mxlinux" -> MX
            "guixsystem" -> Guix
            "vanillaos" -> Vanilla
            "pop-os" -> Pop
            "aosc-os" -> Aosc
            else -> byId[id] ?: Linux
        }
    }
}
