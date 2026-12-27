"""Drives the debug app on an Android emulator against the local Firebase emulators (see .github/workflows/android.yml)."""
import datetime, json, os, re, subprocess, time, urllib.request

PKG = 'app.qawwam.widget'
OUT = os.environ.get('SHOTS', 'shots')
DOCS = 'http://127.0.0.1:8181/v1/projects/demo-qawwam/databases/(default)/documents'
os.makedirs(OUT, exist_ok=True)


def http(method, url, body=None, admin=True):
    r = urllib.request.Request(url, method=method, data=None if body is None else json.dumps(body).encode(),
                               headers={'Content-Type': 'application/json', **({'Authorization': 'Bearer owner'} if admin else {})})
    return json.load(urllib.request.urlopen(r))


def adb(*a):
    return subprocess.run(['adb', *a], check=True, capture_output=True).stdout


def shot(name):
    open(f'{OUT}/{name}.png', 'wb').write(adb('exec-out', 'screencap', '-p'))


def find(label, wait=30):
    end = time.time() + wait
    xml = ''
    while time.time() < end:
        try:
            adb('shell', 'uiautomator', 'dump', '/sdcard/ui.xml')
            xml = adb('exec-out', 'cat', '/sdcard/ui.xml').decode()
        except subprocess.CalledProcessError:
            continue
        for node in re.findall(r'<node [^>]*>', xml):
            if any(re.fullmatch(label, v) for v in re.findall(r'(?:text|content-desc)="([^"]*)"', node)):
                l, t, r, b = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
                return (l + r) // 2, (t + b) // 2
        time.sleep(0.5)
    shot('failed')
    raise AssertionError(f'{label!r} is not on screen:\n{re.findall(r"text=.([^ ]+[^=]*?). resource", xml)}')


def tap(label):
    x, y = find(label)
    adb('shell', 'input', 'tap', str(x), str(y))


def until(check, what):
    for _ in range(40):
        if check():
            return print('ok:', what)
        time.sleep(0.5)
    shot('failed')
    raise AssertionError(what)


day = lambda n: str(datetime.date.today() + datetime.timedelta(n))
s = lambda v: {'stringValue': v}
user = http('POST', 'http://127.0.0.1:9199/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo-key',
            {'email': 'razin@example.com', 'password': 'test-password-1', 'returnSecureToken': True}, admin=False)
base = f"{DOCS}/users/{user['localId']}"
http('PATCH', f'{base}/todo_groups/second', {'fields': {'name': s('Later'), 'sort_order': {'integerValue': '5'}}})
http('PATCH', f'{base}/todo_groups/first', {'fields': {'name': s('Personal'), 'sort_order': {'doubleValue': 0.5}}})
for i, (tid, title, due, urgent, status) in enumerate([
        ('a', 'Book motor service', day(1), False, 'open'), ('b', 'Renew road tax', day(-2), True, 'open'),
        ('c', 'Old finished task', None, False, 'done'), ('d', 'Buy printer ink', None, False, 'open')]):
    http('PATCH', f'{base}/todo_items/{tid}', {'fields': {
        'title': s(title), 'due_date': s(due) if due else {'nullValue': None}, 'is_urgent': {'booleanValue': urgent},
        'status': s(status), 'group_id': s('first'), 'note': s('keep me'), 'created_ms': {'integerValue': str(i)}}})
items = lambda: {d['name'].split('/')[-1]: d['fields'] for d in http('GET', f'{base}/todo_items')['documents']}

adb('install', '-r', 'app/build/outputs/apk/debug/app-debug.apk')
adb('shell', 'appwidget', 'grantbind', '--package', PKG, '--user', '0')
host = lambda: adb('shell', 'am', 'start', '--activity-clear-task', '-n', f'{PKG}/.HostActivity')
host()
find('Tap to connect Qawwam')
shot('1-not-connected')
# The same address the web app opens (connectWidget in src/pages/Settings.tsx).
adb('shell', 'am', 'start', '-c', 'android.intent.category.BROWSABLE',
    f"'intent://connect#Intent;scheme=qawwamwidget;package={PKG};S.rt={user['refreshToken']};S.browser_fallback_url=x;end'")
find('.*razin@example.com.*')
shot('2-confirm')
tap('(?i)connect')
find('(?s)Connected as razin@example.com.*')
shot('3-connected')
host()
find('To-do · 3')
ys = [find(t)[1] for t in ('Renew road tax', 'Book motor service', 'Buy printer ink')]
assert ys == sorted(ys), 'urgent first, then by date'
find('Overdue · .*'), find('Tomorrow')
shot('4-widget')

tap('Mark Book motor service done')
until(lambda: items()['a']['status'] == s('done'), 'ticking a task marks it done in the database')
a = items()['a']
assert a['note'] == s('keep me') and 'integerValue' in a['completed_ms'] and 'timestampValue' in a['updated_at'], a
find('To-do · 2')

tap('Add task')
find('What needs doing\\?')
time.sleep(1)
adb('shell', 'input', 'text', 'Call%sthe%sbank')
shot('5-add')
tap('Add')
until(lambda: len(items()) == 5, 'adding a task saves it')
new = next(v for k, v in items().items() if k not in 'abcd')
assert new['title'] == s('Call the bank') and new['group_id'] == s('first') and new['status'] == s('open'), new
assert set(new) == {'title', 'note', 'due_date', 'is_urgent', 'group_id', 'status', 'completed_ms', 'created_ms', 'created_at', 'updated_at'}, new
find('Call the bank')
shot('6-added')

adb('shell', 'cmd', 'connectivity', 'airplane-mode', 'enable')
time.sleep(3)
tap('Mark Renew road tax done')
find("Couldn(&apos;|')t save that.*")
find('Renew road tax')
shot('7-offline')
adb('shell', 'cmd', 'connectivity', 'airplane-mode', 'disable')
assert items()['b']['status'] == s('open')
print('ok: a tick that cannot be saved comes back with a message')
time.sleep(6)
http('PATCH', f'{base}/todo_items/web?updateMask.fieldPaths=title&updateMask.fieldPaths=status', {'fields': {'title': s('Added on the web'), 'status': s('open')}})
tap('Refresh')
find('Added on the web')
print('ok: refresh picks up changes from the web app')

# The signed file people download: it installs and starts.
adb('uninstall', PKG)
adb('install', '../public/qawwam-widget.apk')
adb('shell', 'am', 'start', '-n', f'{PKG}/.MainActivity')
find('Open Qawwam')
print('ok: the released APK installs and opens')
