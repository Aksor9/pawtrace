# PMTiles reference files

Written by `generate.py` with the Python library of the authors of the format, and checked with their `pmtiles verify`. The tiles are not images, but short contents that the tests can compute.

| File | What it shows |
| --- | --- |
| `one-directory.pmtiles` | Zooms 0 to 4 in one directory. The south is the same tile again and again, and one tile is missing |
| `leaf-directories.pmtiles` | Zooms 0 to 7, too many tiles for the first directory, so it points to others |

Never change a file to make a test pass. If the file is right, the code is wrong.
