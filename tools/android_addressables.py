"""Find desktop copies that the active Android Addressables catalog cannot load."""
import json
import re

DESKTOP_LOCALE = re.compile(
    r'assets/aa/Standalone(?:Linux|Windows)64/(localization-(?:assets-shared_assets_all|'
    r'locales_assets_all|string-tables-[a-z0-9()_-]+_assets_all)\.bundle)\Z')
RUNTIME = '{UnityEngine.AddressableAssets.Addressables.RuntimePath}'


def unused_desktop_locales(archive):
    names = set(archive.namelist())
    candidates = {name for name in names if DESKTOP_LOCALE.fullmatch(name)}
    if not candidates:
        return set()
    config = ['assets/aa/' + name for name in ('catalog.json', 'settings.json')]
    if any(name not in names or archive.getinfo(name).file_size > 8 * 1024 * 1024 for name in config):
        return set()
    catalog, settings = [json.loads(archive.read(name)) for name in config]
    if settings.get('m_buildTarget') != 'Android':
        return set()
    internal = catalog.get('m_InternalIds')
    if not isinstance(internal, list) or not all(isinstance(x, str) for x in internal):
        return set()
    # A custom catalog or initialization setting may intentionally address the desktop folder.
    serialized = json.dumps([catalog, settings]).lower()
    if 'standalonelinux64' in serialized or 'standalonewindows64' in serialized:
        return set()
    locations = set(internal)
    unused = set()
    for entry in candidates:
        basename = DESKTOP_LOCALE.fullmatch(entry)[1]
        if RUNTIME + '/Android/' + basename in locations and 'assets/aa/Android/' + basename in names:
            unused.add(entry)
    return unused
