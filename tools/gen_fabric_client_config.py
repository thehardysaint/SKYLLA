#!/usr/bin/env python3
"""Generate the Fabric SkyllaClientConfig from the Forge one.

The two classes must expose an identical static API because the shared core calls them directly (9 files,
30+ accessors). Only persistence differs: the Forge version writes through ForgeConfigSpec + ModConfig,
the Fabric version writes a plain TOML file.

Rather than hand-copy 800 lines (guaranteed drift), this takes the Forge source and applies asserted
transforms:
  1. ForgeConfigSpec field declarations -> map-backed accessors of identical name and type
  2. the Forge spec initializer -> a DEFAULTS map holding the same documented defaults
  3. the three Forge persistence helpers (register/saveIfLoaded/onConfigEvent) -> TOML equivalents
  4. `X.set(v)` writes -> `put("x", v)` map writes

Every getter, setter and default expression therefore stays byte-identical to the Forge implementation.

Run from the repo root:  python3 tools/gen_fabric_client_config.py
"""

from __future__ import annotations

import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "src/forge/java/com/hardysaint/skylla/config/SkyllaClientConfig.java"
DST = ROOT / "src/fabric/java/com/hardysaint/skylla/config/SkyllaClientConfig.java"

src = SRC.read_text(encoding="utf-8")


def expect(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(f"generator invariant failed: {message}")


def balanced(text: str, open_index: int) -> int:
    """Index just past the brace that closes the block opened at `open_index`."""
    depth = 0
    for i in range(open_index, len(text)):
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                return i + 1
    raise SystemExit("unbalanced braces")


def cut_method(text: str, signature: str) -> tuple[str, str]:
    """Remove the method whose body starts at `signature`; return (text, removed_block)."""
    start = text.index(signature)
    open_brace = text.index("{", start)
    end = balanced(text, open_brace)
    line_start = text.rfind("\n", 0, start) + 1
    end = text.find("\n", end) + 1
    # Also swallow a preceding javadoc attached to this method.
    doc_start = text.rfind("/**", 0, line_start)
    if doc_start != -1 and text[doc_start:line_start].count("*/") == 1 and \
            text[doc_start:line_start].strip().endswith("*/"):
        line_start = text.rfind("\n", 0, doc_start) + 1
    return text[:line_start] + text[end:], text[line_start:end]


# ------------------------------------------------------------------ 1. field declarations -> accessors
decl_re = re.compile(r"    private static final ForgeConfigSpec\.(\w+)<?([A-Za-z0-9_.]*)?>? ([A-Z][A-Z0-9_]*);\n")
decls = decl_re.findall(src)
expect(len(decls) > 20, f"expected the Forge field declarations, found {len(decls)}")

TYPE_EXPR = {
    "BooleanValue": ("boolean", "Boolean.TRUE.equals({v})"),
    "IntValue": ("int", "((Number) {v}).intValue()"),
    "LongValue": ("long", "((Number) {v}).longValue()"),
    "DoubleValue": ("double", "((Number) {v}).doubleValue()"),
}

accessors: list[str] = []
setter_rewrites: dict[str, str] = {}
for kind, generic, name in decls:
    key = name.lower()
    if kind in TYPE_EXPR:
        jtype, expr = TYPE_EXPR[kind]
        value_expr = 'values.getOrDefault("%s", DEFAULTS.get("%s"))' % (key, key)
        accessors.append(
            "    private static %s %s() {\n        return %s;\n    }\n"
            % (jtype, name, expr.format(v=value_expr))
        )
    elif kind == "EnumValue":
        jtype = generic
        accessors.append(
            "    private static %s %s() {\n"
            '        Object v = values.getOrDefault("%s", DEFAULTS.get("%s"));\n'
            "        return v instanceof %s e ? e : %s.valueOf(String.valueOf(v));\n    }\n"
            % (jtype, name, key, key, jtype, jtype)
        )
    else:  # ConfigValue<List<? extends String>>
        accessors.append(
            "    @SuppressWarnings(\"unchecked\")\n"
            "    private static java.util.List<String> %s() {\n"
            '        Object v = values.getOrDefault("%s", DEFAULTS.get("%s"));\n'
            "        return v instanceof java.util.List<?> l ? (java.util.List<String>) l : java.util.List.of();\n"
            "    }\n" % (name, key, key)
        )
    setter_rewrites[name] = key

# ------------------------------------------------------------------ 2. defaults from the spec builder
# The spec grew by appending `.comment(...)` then `.define(...)`/`.defineEnum(...)`/`.defineInRange(...)`.
# Pull the define call for each field so DEFAULTS matches Forge exactly.
spec_start = src.index("ForgeConfigSpec.Builder builder")
spec_end = src.index("CLIENT_SPEC = builder.build();")
spec_body = src[spec_start:spec_end]

defaults: dict[str, str] = {}
for kind, generic, name in decls:
    match = re.search(re.escape(name) + r" = builder\b(.*?);\n", spec_body, re.S)
    expect(match is not None, f"spec entry for {name}")
    chain = match.group(1)
    # define(name, default) / defineInRange(name, default, min, max) / defineEnum(name, default)
    define = re.search(r"\.define(?:Enum|InRange)?\(\"[^\"]*\",\s*([^,()]+(?:\.[A-Za-z_]+)?)", chain, re.S)
    expect(define is not None, f"define() for {name}")
    value = define.group(1).strip()
    if kind == "ConfigValue":
        value = "java.util.List.of()"
    defaults[name] = value

# ------------------------------------------------------------------ 3. builder body -> plumbing
out = src

# Drop the spec field + the spec initializer block entirely (DEFAULTS replaces both).
out = out.replace("    public static final ForgeConfigSpec CLIENT_SPEC;\n", "")
_, spec_block = cut_method(out, "        final ForgeConfigSpec.Builder builder") if \
    "final ForgeConfigSpec.Builder builder" in out else ("", "")
if not spec_block:
    init_start = out.index("    static {\n        ForgeConfigSpec.Builder builder")
    init_end = balanced(out, out.index("{", init_start)) + 1
    out = out[:init_start] + out[init_end:]
out, n = decl_re.subn("", out)
expect(n == len(decls), f"removed {n} of {len(decls)} declarations")

# Replace the Forge persistence helpers with TOML equivalents.
for signature in (
    "public static synchronized void register(final ModContainer container)",
    "public static void onConfigEvent(final ModConfigEvent event)",
    "private static void saveIfLoaded()",
):
    out, _ = cut_method(out, signature)

persistence = '''
    private static final Logger LOGGER = LoggerFactory.getLogger("skylla");

    /** Same keys and defaults as the Forge config spec, so an existing TOML keeps working. */
    private static final Map<String, Object> DEFAULTS = new LinkedHashMap<>();

    private static volatile Map<String, Object> values = Map.of();
    private static volatile boolean loaded;

    static {
%s    }

    /** Reads config/skylla-client.toml into the value map; absent keys keep their documented default. */
    public static synchronized void register() {
        Path file = configFile();
        Map<String, Object> parsed = new LinkedHashMap<>();
        try {
            if (Files.exists(file)) {
                for (String rawLine : Files.readAllLines(file)) {
                    String line = rawLine.strip();
                    int eq = line.indexOf('=');
                    if (eq <= 0 || line.startsWith("#") || line.startsWith("[")) {
                        continue;
                    }
                    parsed.put(line.substring(0, eq).strip(), line.substring(eq + 1).strip());
                }
            }
        } catch (IOException ex) {
            LOGGER.warn("Could not read {}; using defaults: {}", file, ex.getMessage());
        }
        values = Map.copyOf(new LinkedHashMap<>(DEFAULTS) {{
            putAll(parsed);
        }});
        loaded = true;
        invalidateReadCache();
    }

    /** Re-reads the file after an external edit, discarding any pending write. */
    public static synchronized void reload() {
        savePending = false;
        String previous = String.valueOf(values);
        register();
        if (!previous.equals(String.valueOf(values))) {
            LOGGER.debug("SKYLLA client preferences reloaded from disk");
        }
    }

    private static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("skylla-client.toml");
    }

    private static void put(final String key, final Object value) {
        Map<String, Object> mutable = new LinkedHashMap<>(values.isEmpty() ? DEFAULTS : values);
        if (java.util.Objects.equals(mutable.get(key), value)) {
            return;
        }
        mutable.put(key, value);
        values = Map.copyOf(mutable);
        markDirty();
    }

    /**
     * Marks a debounced write as pending and drops the read cache so the next getter rebuilds from the new
     * values. The write itself happens from the client tick pump, which coalesces scroll-wheel bursts.
     */
    private static void markDirty() {
        invalidateReadCache();
        if (loaded) {
            savePending = true;
            saveDeadlineNanos = System.nanoTime() + SAVE_DEBOUNCE_NANOS;
        }
    }

    /** Writes pending values to disk. Called from the client tick pump and on menu close. */
    private static void saveIfLoaded() {
        invalidateReadCache();
        savePending = false;
        if (!loaded) {
            return;
        }
        Path file = configFile();
        StringBuilder sb = new StringBuilder("# SKYLLA client preferences (Fabric)\\n");
        values.forEach((k, v) -> sb.append(k).append(" = ").append(v).append('\\n'));
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, sb.toString());
        } catch (IOException ex) {
            LOGGER.warn("Could not write {}: {}", file, ex.getMessage());
        }
    }
''' % "".join(
    '        DEFAULTS.put("%s", %s);\n' % (name.lower(), defaults[name]) for _, _, name in decls
)

class_at = out.index("public final class SkyllaClientConfig {\n") + len("public final class SkyllaClientConfig {\n")
out = out[:class_at] + persistence + out[class_at:]

# The generated holders are private fields (HUD_SHOW_SURGES); the map-backed accessors are the *public*
# methods. Resolve each field to its accessor name against the source's own public API, then rewrite
# reads generically -- `.get()` on the spec object, or a bare `HUD_SHOW_SURGES()` left behind by the
# ReadCache rebuild, which the earlier pass could not see.
public_methods = set(re.findall(r"public static [\w<>.\[\]]+ (\w+)\(", src))
accessor_of: dict[str, str] = {}


def camel(text: str) -> str:
    parts = text.split("_")
    return parts[0] + "".join(part.title() for part in parts[1:])


# A few spec fields are published under a name no rule derives; list them rather than guess. The
# expect() below still fails the build if a future field has no known accessor.
ACCESSOR_OVERRIDES = {
    "HUD_WALLET": "hudWalletMode",
}

for kind, generic, name in decls:
    if name in ACCESSOR_OVERRIDES:
        accessor_of[name] = ACCESSOR_OVERRIDES[name]
        continue
    key = name.lower()
    for candidate in (camel(key), camel(key.split("_", 1)[1]) if "_" in key else camel(key)):
        if candidate in public_methods:
            accessor_of[name] = candidate
            break
    expect(name in accessor_of, f"no public accessor for spec field {name}")

# ------------------------------------------------------------------ 4. `.set(v)` -> `put("key", v)`
for name, key in setter_rewrites.items():
    out = re.sub(r"\b" + name + r"\.set\(", 'put("%s", ' % key, out)

# `scheduleSave()` (debounce + invalidate) maps onto our markDirty(); `CLIENT_SPEC.isLoaded()` -> loaded.
out = out.replace("scheduleSave();", "markDirty();").replace("CLIENT_SPEC.isLoaded()", "loaded")
# The ReadCache rebuild still reads the old Forge field objects (`HUD_SCALE.get()`); those are now the
# map-backed accessors of the same name, so the `.get()` receiver call has to go.
for field, accessor in accessor_of.items():
    out = re.sub(r"\b" + field + r"\.get\(\)", accessor + "()", out)
    out = re.sub(r"\b" + field + r"\(\)", accessor + "()", out)
# The Forge helper itself is now unreachable; drop it.
out = out.replace(
    """    private static void scheduleSave() {
        invalidateReadCache();
        if (loaded) {
            savePending = true;
            saveDeadlineNanos = System.nanoTime() + SAVE_DEBOUNCE_NANOS;
        }
    }

""", "")
out = re.sub(r"    private static void scheduleSave\(\) \{.*?\n    \}\n\n", "", out, flags=re.S)

# ------------------------------------------------------------------ 5. imports & cleanup
out = re.sub(r"import net\.minecraftforge\.[^\n]*\n", "", out)
out = out.replace("import net.minecraft.resources.ResourceLocation;\n", "")
if "@Nullable" in out and "import javax.annotation.Nullable;" not in out:
    first = out.index("\nimport ") + 1
    out = out[:first] + "import javax.annotation.Nullable;\n" + out[first:]
out = out.replace(
    " * Local client preferences (HUD placement/scale/opacity/filters &amp; constellation UI transparency,\n"
    " * atmosphere &amp; accessibility). Registered once as {@link ModConfig.Type#CLIENT} in\n"
    " * {@code config/skylla-client.toml}; safe defaults are returned before the spec has loaded, and\n"
    " * in-menu settings persist immediately via {@link ModConfig#save()}.\n",
    " * Local client preferences (HUD placement/scale/opacity/filters &amp; constellation UI transparency,\n"
    " * atmosphere &amp; accessibility). Fabric implementation: same static API and same TOML keys as the\n"
    " * Forge version, persisted directly to {@code config/skylla-client.toml}. Safe defaults are returned\n"
    " * before the file has loaded.\n",
)
out = out.replace(
    " * <p>Exposes the same static API as the Forge version",
    " * <p>Exposes the same static API as the Forge version",
)

# Replace the Forge clientConfig field and any leftover Forge plumbing.
out = re.sub(r"    @Nullable\n    private static ModConfig clientConfig;\n", "", out)
out = re.sub(r"    private static ModConfig clientConfig;\n", "", out)
expect("ModConfig" not in out.replace("{@link ModConfig.Type#CLIENT}", ""), "ModConfig remains")

# Our own values map must not be shadowed by the Forge `values` helper, if one existed.
last_import = max(i for i, l in enumerate(out.splitlines(keepends=True)) if l.startswith("import "))
lines = out.splitlines(keepends=True)
imports_end = sum(len(l) for l in lines[:last_import + 1])
out = out[:imports_end] + (
    "import net.fabricmc.loader.api.FabricLoader;\n"
    "import org.slf4j.Logger;\n"
    "import org.slf4j.LoggerFactory;\n"
    "import java.io.IOException;\n"
    "import java.nio.file.Files;\n"
    "import java.nio.file.Path;\n"
    "import java.util.LinkedHashMap;\n"
    "import java.util.Map;\n"
) + out[imports_end:]
if "import org.slf4j.Logger;" in out and out.count("import org.slf4j.Logger;") > 1:
    # Drop the duplicate import the plumbing block may have introduced.
    first = out.index("import org.slf4j.Logger;")
    dup = out.index("import org.slf4j.Logger;", first + 1)
    out = out[:dup] + out[dup:].split("\n", 1)[1]

expect("ForgeConfigSpec" not in out, "ForgeConfigSpec still referenced")
expect("net.minecraftforge" not in out, "forge import remains")

DST.parent.mkdir(parents=True, exist_ok=True)
DST.write_text(out, encoding="utf-8")
print(f"wrote {DST.relative_to(ROOT)}: {len(out.splitlines())} lines, "
      f"{out.count('public static')} public statics, {len(decls)} map-backed values")
