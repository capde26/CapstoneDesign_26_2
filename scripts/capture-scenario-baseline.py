"""Save synthetic metadata and object version references outside the repository."""
import json
import os
from pathlib import Path
import subprocess
import sys

targets = json.loads(Path(sys.argv[1]).read_text())
output = Path(sys.argv[2])
output.mkdir(parents=True, exist_ok=True, mode=0o700)

def aws(*args):
    result = subprocess.run(['aws', '--region', 'ap-northeast-2', '--no-cli-pager', *args, '--output', 'json'], capture_output=True, text=True)
    if result.returncode:
        raise RuntimeError(result.stderr)
    return json.loads(result.stdout or '{}')

def save(path, content):
    descriptor = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(descriptor, 'w') as stream:
        json.dump(content, stream, indent=2)

for key, target in targets.items():
    assert target['environment'] == f'research-{key}'
    directory = output / key
    directory.mkdir(exist_ok=True, mode=0o700)
    for kind in ('folders', 'photos'):
        save(directory / f'{kind}.json', aws('dynamodb', 'scan', '--table-name', target[f'{kind}_table'], '--consistent-read'))
    save(directory / 'object-versions.json', aws('s3api', 'list-object-versions', '--bucket', target['photos_bucket']))
    print(f'Scenario {key.upper()} metadata and S3 version references captured')
