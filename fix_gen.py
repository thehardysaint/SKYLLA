import pathlib
import re

p = pathlib.Path("/home/user/Skylla/tools/gen_fabric_client_config.py")
s = p.read_text()

# Replace the fragile regex-driven bootstrap splice with deterministic index slicing:
# keep everything from `public final class` through the inserted accessors, then jump straight to the
# first getter (identified by the Forge readCache record, which precedes all getters).
old = '''# Replace the Forge bootstrap region (everything from CLIENT_SPEC creation up to the first getter).
body = re.sub(r"(public final class SkyllaClientConfig \\{\\n)(?:.*?)(?=\\n    public static )",
              lambda m: m.group(1) + fabric_bootstrap.lstrip("\\n"), body, count=1, flags=re.S)
body = body.replace("    private SkyllaClientConfig()\\n    {\\n    }\\n", "")'''

new = '''# Splice deterministically: class header + accessors + bootstrap, then jump to the first real getter.
# The Forge class declares the ReadCache record right before rebuildReadCache; the user-facing getters
# begin immediately after it, so we find that anchor rather than guessing with a regex.
class_start = body.index("public final class SkyllaClientConfig {")
first_getter = body.index("    private record ReadCache(")
tail = body[first_getter:]
# Drop the Forge-only cache-plumbing helpers that follow the record (they reference readCacheDirty etc.).
tail = tail[tail.index("    /**"):] if "    /**" in tail else tail
body = body[:class_start] + "public final class SkyllaClientConfig {\\n" + fabric_bootstrap.lstrip("\\n") + "\\n" + tail'''

assert old in s, "anchor not found"
s = s.replace(old, new)
p.write_text(s)
print("generator splice fixed")
