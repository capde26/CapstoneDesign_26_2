"""Verify workload policies allow their own data and deny sibling scenario data."""
import json
from pathlib import Path
import subprocess
import sys

targets = json.loads(Path(sys.argv[1]).read_text())
results = []
for source, target in targets.items():
    for action, resources in (
        ('s3:GetObject', {key: 'arn:aws:s3:::' + value['photos_bucket'] + '/isolation-check' for key, value in targets.items()}),
        ('dynamodb:UpdateItem', {key: 'arn:aws:dynamodb:ap-northeast-2:967307910041:table/' + value['photos_table'] for key, value in targets.items()}),
    ):
        response = subprocess.run(['aws', 'iam', 'simulate-principal-policy', '--policy-source-arn', target['role_arn'], '--action-names', action, '--resource-arns', *resources.values(), '--output', 'json'], text=True, capture_output=True)
        if response.returncode:
            raise RuntimeError(response.stderr)
        evaluations = {}
        for entry in json.loads(response.stdout)['EvaluationResults']:
            if entry.get('ResourceSpecificResults'):
                for item in entry['ResourceSpecificResults']:
                    evaluations[item['EvalResourceName']] = item['EvalResourceDecision']
            else:
                evaluations[entry['EvalResourceName']] = entry['EvalDecision']
        for sibling, resource in resources.items():
            decision = evaluations[resource]
            passed = (decision == 'allowed') if sibling == source else (decision in ('implicitDeny', 'explicitDeny'))
            results.append({'source': source, 'target': sibling, 'action': action, 'decision': decision, 'passed': passed})
            if not passed:
                raise RuntimeError(f'Unexpected permission: {source} {action} {sibling} {decision}')
Path(sys.argv[2]).write_text(json.dumps(results, indent=2))
print(f'{len(results)} workload permission evaluations passed (own data allowed, sibling data denied)')
