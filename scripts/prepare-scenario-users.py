"""Create synthetic lab identities; passwords stay in a private file outside Git."""
import json
import os
from pathlib import Path
import secrets
import subprocess
import sys
import tempfile

targets_path, credentials_path = map(Path, sys.argv[1:3])
targets = json.loads(targets_path.read_text())
credentials_path.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
records = json.loads(credentials_path.read_text()) if credentials_path.exists() else {}

def aws(operation, **values):
    # A private temporary request file keeps passwords out of command arguments.
    with tempfile.NamedTemporaryFile(mode='w', suffix='.json') as request:
        json.dump(values, request)
        request.flush()
        response = subprocess.run(
            ['aws', 'cognito-idp', operation, '--region', 'ap-northeast-2', '--cli-input-json', 'file://' + request.name, '--output', 'json'],
            text=True, capture_output=True,
        )
    if response.returncode:
        raise RuntimeError(f'{operation} failed: {response.stderr}')
    return json.loads(response.stdout or '{}')

def save():
    fd = os.open(credentials_path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(fd, 'w') as output:
        json.dump(records, output, indent=2)
    credentials_path.chmod(0o600)

for key, target in targets.items():
    assert key in ('a', 'b', 'c') and target['environment'] == f'research-{key}'
    entry = records.setdefault(key, {'frontend_url': target['frontend_url'], 'accounts': {}})
    entry['frontend_url'] = target['frontend_url']
    save()
    for role in ('attacker', 'owner', 'control'):
        if entry['accounts'].get(role, {}).get('ready'):
            continue
        account = entry['accounts'].setdefault(role, {
            'email': f'{role}@research-{key}.example.com',
            'password': secrets.token_urlsafe(24) + 'Aa1!',
        })
        save()
        try:
            user = aws('admin-create-user', UserPoolId=target['user_pool_id'], Username=account['email'], MessageAction='SUPPRESS', UserAttributes=[{'Name':'email', 'Value':account['email']}, {'Name':'email_verified', 'Value':'true'}, {'Name':'name', 'Value':f'Lab {key.upper()} {role}'}])
            account['username'] = user['User']['Username']
        except RuntimeError as error:
            if 'UsernameExistsException' not in str(error):
                raise
        aws('admin-set-user-password', UserPoolId=target['user_pool_id'], Username=account['email'], Password=account['password'], Permanent=True)
        account['ready'] = True
        save()
        print(f'Scenario {key.upper()}: {role} test account ready', flush=True)
