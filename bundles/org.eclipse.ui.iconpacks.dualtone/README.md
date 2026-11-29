# Eclipse Platform UI Dual-Tone Icon Pack

This bundle provides an icon pack (see the `org.eclipse.e4.ui.iconpacks.iconPacks` extension point) that replaces
icons of the Eclipse Platform UI bundles with the dual-tone icons designed in the
[eclipse-dual-tone](https://github.com/eclipse-platform/ui-best-practices/tree/main/iconpacks/eclipse-dual-tone)
icon project. Enable it via _Preferences > General > Appearance_ and restart.

The pack only contains replacements for icons of bundles in this repository. Other projects, such as JDT or PDE, can
provide icon packs for their own bundles, which the user combines with this one.

## Updating the icons

`icons/` and `iconpack.properties` are generated from the `icon-mapping.json` and the `dual-tone-icons/` of the
eclipse-dual-tone icon project. Do not edit them manually but regenerate them:

```bash
git clone https://github.com/eclipse-platform/ui-best-practices.git
python3 generate_iconpack.py ui-best-practices/iconpacks/eclipse-dual-tone $(git -C ui-best-practices rev-parse --short HEAD)
```

The script includes only originals that exist in the bundles of this repository and removes Inkscape editor metadata
from the icons.
