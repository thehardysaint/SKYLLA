"""Generates a minimal valid 3x3x3 Minecraft structure NBT for GameTests."""
import gzip, struct, pathlib

def tag_header(tag_type: int, name: str) -> bytes:
    nb = name.encode('utf-8')
    return struct.pack('>BH', tag_type, len(nb)) + nb

def tag_int(name: str, val: int) -> bytes:
    return tag_header(3, name) + struct.pack('>i', val)

def tag_string(name: str, val: str) -> bytes:
    vb = val.encode('utf-8')
    return tag_header(8, name) + struct.pack('>H', len(vb)) + vb

def tag_list_int(name: str, vals: list[int]) -> bytes:
    return tag_header(9, name) + struct.pack('>Bi', 3, len(vals)) + b''.join(struct.pack('>i', v) for v in vals)

def tag_list_compound(name: str, compounds: list[bytes]) -> bytes:
    return tag_header(9, name) + struct.pack('>Bi', 10, len(compounds)) + b''.join(compounds)

# Air palette entry
palette_air = tag_string("Name", "minecraft:air") + b'\x00'
# Single block at (0,0,0) with state 0 (air)
block0 = tag_list_int("pos", [0, 0, 0]) + tag_int("state", 0) + b'\x00'

root_payload = (
    tag_int("DataVersion", 3465) +
    tag_list_int("size", [3, 3, 3]) +
    tag_list_compound("palette", [palette_air]) +
    tag_list_compound("blocks", [block0]) +
    tag_list_compound("entities", [])
)
root = tag_header(10, "") + root_payload + b'\x00'

out = pathlib.Path("src/main/resources/data/skylla/structures/skyllagametests.empty3x3.nbt")
out.write_bytes(gzip.compress(root, mtime=0))
print(f"Wrote {out} ({out.stat().st_size} bytes)")
