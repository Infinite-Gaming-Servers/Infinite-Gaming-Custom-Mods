"""Expected server observer registrations for each supported Infinite Prism distribution."""

PKG = "com.infinitegamingservers.prism"
CORE = "infinite_prism.mixins.json"
FABRIC = {
    CORE: {"PlayerActionMixin", "LevelMutationMixin"},
    "infinite_prism.snowform.mixins.json": {"SnowFormSelectionMixin", "SnowFormResultMixin"},
    "infinite_prism.natural.mixins.json": {
        "SnowFadeSelectionMixin", "SnowFadeResultMixin", "IceFormSelectionMixin",
        "IceFormResultMixin", "CropSchedulerMixin", "CropCommitMixin"},
    "infinite_prism.activity.mixins.json": {
        "SignPacketMixin", "InventoryMenuMixin", "InventoryPacketMixin", "BlockUseToggleMixin",
        "BlockUsePacketMixin", "BucketNativeMixin", "BucketPacketMixin"},
}
NATIVE = {
    CORE: FABRIC[CORE],
    "infinite_prism.snowfade-loader.mixins.json": {"LoaderSnowFadeSelectionMixin", "LoaderSnowFadeResultMixin"},
    "infinite_prism.crop-loader.mixins.json": {"LoaderCropCommitMixin"},
}
ENTRYPOINTS = {PKG + "." + c for c in (
    "FabricPrism", "SnowFormEntrypoint", "NaturalAuditEntrypoint", "ActivityMetadataEntrypoint")}


def exact_list(actual, expected):
    """Reject missing, duplicate, unexpected, and malformed registrations; order is immaterial."""
    return (isinstance(actual, list) and all(isinstance(v, str) for v in actual)
            and len(actual) == len(expected) and set(actual) == set(expected))


def manifest_configs(raw):
    """MixinConfigs is a main-section attribute; JAR manifests fold its value across lines."""
    # Unfold at the byte level, before decoding a potentially split UTF-8 sequence.
    unfolded = raw.replace(b"\r\n", b"\n").replace(b"\r", b"\n").replace(b"\n ", b"")
    main = unfolded.partition(b"\n\n")[0].decode("utf-8")
    attrs = [line.partition(":")[2].strip() for line in main.splitlines()
             if line.partition(":")[0].lower() == "mixinconfigs"]
    return [name.strip() for name in attrs[0].split(",")] if len(attrs) == 1 else []


def validate_observers(target, configs, load, files):
    expected = FABRIC if target == "fabric" else NATIVE
    if not exact_list(configs, expected):
        return "missing, duplicate, or unexpected mixin configuration"
    for name, members in expected.items():
        obj = load(name)
        if not isinstance(obj, dict) or obj.get("package") != PKG + ".mixin":
            return name + ": wrong package"
        injectors = obj.get("injectors")
        requirement = injectors.get("defaultRequire") if isinstance(injectors, dict) else None
        if obj.get("required") is not True or type(requirement) is not int or requirement != 1:
            return name + ": optional configuration or injection"
        if not exact_list(obj.get("server"), members) or obj.get("client") or obj.get("mixins"):
            return name + ": unexpected server/common/client registration"
        path = (PKG + ".mixin.").replace(".", "/")
        if any(path + member + ".class" not in files for member in members):
            return name + ": observer class missing"
    return None
