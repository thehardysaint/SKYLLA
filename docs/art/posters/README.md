# SKYLLA release posters

One 3200×1800 poster per released version, rendered from that tag's own rune catalog and chest odds by
`tools/render_release_trees.py`. `vX.Y.Z.png` belongs to tag `vX.Y.Z`.

They live here, not on the GitHub releases: a release page is a list of downloads, and a 700 KB PNG next
to the jars reads as one more thing you must download. Release bodies are text only.

```bash
python3 tools/render_release_trees.py --out build/release-art --tags vX.Y.Z --upload   # render + publish here
python3 tools/sync_release_art.py --render-missing                                    # fill in anything missing
python3 tools/sync_release_art.py --verify                                            # fail if a release has no poster
```

The Release workflow renders a missing poster for the version being published, and `tools/check_static.py`
fails if a `releases/v*` directory has no matching poster or still contains a PNG.
