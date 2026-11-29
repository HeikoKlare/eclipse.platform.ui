#!/usr/bin/env python3
###############################################################################
# Copyright (c) 2026 Vector Informatik GmbH and others.
#
# This program and the accompanying materials
# are made available under the terms of the Eclipse Public License 2.0
# which accompanies this distribution, and is available at
# https://www.eclipse.org/legal/epl-2.0/
#
# SPDX-License-Identifier: EPL-2.0
###############################################################################
"""Generates the dual-tone icon pack of the Eclipse Platform UI.

Reads icon-mapping.json and the dual-tone icons of the eclipse-dual-tone icon
pack in https://github.com/eclipse-platform/ui-best-practices and writes the
icons and the mapping file of this bundle. Only originals that exist in the
bundles of this repository are included. Inkscape editor metadata is removed
from the icons.

Usage: generate_iconpack.py <path to iconpacks/eclipse-dual-tone> [<source commit>]
"""

import json
import os
import re
import sys
import xml.etree.ElementTree as ET

BUNDLE_DIR = os.path.dirname(os.path.abspath(__file__))
BUNDLES_DIR = os.path.dirname(BUNDLE_DIR)
ICONS_DIR = 'icons'
MAPPING_FILE = 'iconpack.properties'
IMAGE_EXTENSION = re.compile(r'\.(png|gif|svg|jpe?g|bmp|ico|tiff?)$', re.IGNORECASE)

SVG_NS = 'http://www.w3.org/2000/svg'
EDITOR_NAMESPACES = (
    'http://www.inkscape.org/namespaces/inkscape',
    'http://sodipodi.sourceforge.net/DTD/sodipodi-0.dtd',
)


def source_folders(bundle):
    """Returns the source folders of a bundle, as class-relative icons are
    located in them while their runtime path is relative to the bundle root."""
    folders = []
    build_properties = os.path.join(BUNDLES_DIR, bundle, 'build.properties')
    if os.path.exists(build_properties):
        with open(build_properties, encoding='utf-8') as f:
            content = f.read().replace('\\\n', '')
        for line in content.splitlines():
            if line.startswith('source.'):
                folders += [v.strip() for v in line.split('=', 1)[1].split(',') if v.strip()]
    return folders


def original_exists(original):
    bundle, _, path = original.partition('/')
    bundle_dir = os.path.join(BUNDLES_DIR, bundle)
    if not path or not os.path.isdir(bundle_dir):
        return False
    candidates = [os.path.join(bundle_dir, path)]
    candidates += [os.path.join(bundle_dir, folder, path) for folder in source_folders(bundle)]
    return any(os.path.isfile(candidate) for candidate in candidates)


def is_editor_name(name):
    return any(name.startswith('{' + ns + '}') for ns in EDITOR_NAMESPACES)


def strip_editor_metadata(element):
    for child in list(element):
        if is_editor_name(child.tag):
            element.remove(child)
        else:
            strip_editor_metadata(child)
    for attribute in list(element.attrib):
        if is_editor_name(attribute):
            del element.attrib[attribute]
    if element.tag == '{%s}defs' % SVG_NS and len(element) == 0:
        return True
    return False


def clean_svg(source, target):
    ET.register_namespace('', SVG_NS)
    tree = ET.parse(source)
    root = tree.getroot()
    strip_editor_metadata(root)
    for defs in root.findall('{%s}defs' % SVG_NS):
        if len(defs) == 0:
            root.remove(defs)
    tree.write(target, encoding='UTF-8', xml_declaration=True)
    with open(target, 'a', encoding='utf-8') as f:
        f.write('\n')


def mapping_keys(entries):
    """Returns the mapping key per original: without the image file extension, so
    that it matches the icon in all formats, unless originals that differ only in
    their extension are replaced by different icons."""
    icons_by_stem = {}
    for original, icon in entries.items():
        icons_by_stem.setdefault(IMAGE_EXTENSION.sub('', original), set()).add(icon)
    keys = {}
    for original in entries:
        stem = IMAGE_EXTENSION.sub('', original)
        keys[original] = stem if len(icons_by_stem[stem]) == 1 else original
    return keys


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(1)
    pack_dir = sys.argv[1]
    source_commit = sys.argv[2] if len(sys.argv) > 2 else None
    with open(os.path.join(pack_dir, 'icon-mapping.json'), encoding='utf-8') as f:
        mapping = json.load(f)

    entries = {}
    used_icons = set()
    skipped = 0
    for icon, originals in mapping.items():
        source = os.path.join(pack_dir, 'dual-tone-icons', icon)
        if not os.path.isfile(source):
            print('Missing dual-tone icon: ' + icon, file=sys.stderr)
            continue
        for original in originals:
            if not original.split('/', 1)[0] in os.listdir(BUNDLES_DIR):
                continue
            if not original_exists(original):
                print('Original icon not found: ' + original, file=sys.stderr)
                skipped += 1
                continue
            if original in entries and entries[original] != icon:
                print('Conflicting replacements for %s: %s, %s' % (original, entries[original], icon),
                      file=sys.stderr)
                continue
            entries[original] = icon
            used_icons.add(icon)

    icons_dir = os.path.join(BUNDLE_DIR, ICONS_DIR)
    os.makedirs(icons_dir, exist_ok=True)
    for existing in os.listdir(icons_dir):
        os.remove(os.path.join(icons_dir, existing))
    for icon in sorted(used_icons):
        clean_svg(os.path.join(pack_dir, 'dual-tone-icons', icon), os.path.join(icons_dir, icon))

    with open(os.path.join(BUNDLE_DIR, MAPPING_FILE), 'w', encoding='utf-8') as f:
        f.write('# Generated by generate_iconpack.py from the eclipse-dual-tone icon pack of\n')
        f.write('# https://github.com/eclipse-platform/ui-best-practices')
        f.write(' (commit %s)\n' % source_commit if source_commit else '\n')
        f.write('# <bundle>/<path of original icon, preferably without file extension> = <path of replacement icon>\n')
        keys = mapping_keys(entries)
        icons_by_key = {keys[original]: icon for original, icon in entries.items()}
        for key in sorted(icons_by_key):
            escaped = re.sub(r'([:= ])', r'\\\1', key)
            f.write('%s = %s/%s\n' % (escaped, ICONS_DIR, icons_by_key[key]))
    print('%d icons replace %d original icons, %d originals not found' % (len(used_icons), len(entries), skipped))


if __name__ == '__main__':
    main()
