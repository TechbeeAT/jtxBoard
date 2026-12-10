# Bundled JavaScript

`app/src/main/assets/mermaid/mermaid.min.js` is the unchanged single-file build of
[Mermaid](https://mermaid.js.org) (MIT license, see `app/src/main/assets/mermaid/LICENSE.txt`).
It draws ```` ```mermaid ```` diagrams in notes, see `ObsidianMermaid.kt`.

`package.json` and `package-lock.json` pin the version, so that the bundle can be checked for
known vulnerabilities:

```
osv-scanner scan source -L app/assets-sources/package-lock.json
```

To update Mermaid:

1. Change the version in `package.json`, then run `npm install --package-lock-only --ignore-scripts`.
2. Scan the lockfile as above.
3. Copy `dist/mermaid.min.js` and `LICENSE` of the same version from the npm package
   (`npm pack mermaid@<version>`) to `app/src/main/assets/mermaid/`.
