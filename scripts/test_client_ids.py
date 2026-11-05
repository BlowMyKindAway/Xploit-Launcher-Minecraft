import struct
import json

ids = [
    '435443705055543306',
    '383226320970055681',
    '407584145749704705',
    '854274950482591744',
    '1048386529686118430',
    '960920786598539264',
    '719946849488339025',
    '860183917172555776',
    '1089922896500793444',
    '903289053988655114'
]

for cid in ids:
    try:
        with open(r'\\.\pipe\discord-ipc-0', 'r+b', buffering=0) as pipe:
            payload = json.dumps({'v': 1, 'client_id': cid}).encode('utf-8')
            pipe.write(struct.pack('<II', 0, len(payload)) + payload)
            resp = pipe.read(8)
            op, length = struct.unpack('<II', resp)
            data = json.loads(pipe.read(length).decode('utf-8'))
            if data.get('cmd') == 'DISPATCH' and data.get('evt') == 'READY':
                app = data.get('data', {}).get('application', {})
                print(f"[SUCCESS] {cid} -> {app.get('name')}")
            else:
                msg = data.get('message', 'error')
                print(f"[FAIL] {cid} -> {msg}")
    except Exception as e:
        print(f"Error {cid}: {e}")
