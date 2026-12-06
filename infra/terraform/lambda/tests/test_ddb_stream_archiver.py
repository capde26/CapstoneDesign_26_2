import importlib.util
import json
import os
import sys
import types
import unittest
from pathlib import Path


class FakeS3:
    def __init__(self):
        self.calls = []

    def put_object(self, **kwargs):
        self.calls.append(kwargs)


fake_s3 = FakeS3()
fake_boto3 = types.ModuleType("boto3")
fake_boto3.client = lambda service: fake_s3
sys.modules["boto3"] = fake_boto3
os.environ["AUDIT_BUCKET"] = "research-audit-test"

module_path = Path(__file__).parents[1] / "ddb_stream_archiver.py"
spec = importlib.util.spec_from_file_location("ddb_stream_archiver", module_path)
archiver = importlib.util.module_from_spec(spec)
spec.loader.exec_module(archiver)


class DdbStreamArchiverTest(unittest.TestCase):
    def setUp(self):
        fake_s3.calls.clear()

    def test_archives_old_and_new_images_to_restricted_prefix(self):
        record = {
            "eventID": "event-123",
            "eventName": "MODIFY",
            "eventSourceARN": (
                "arn:aws:dynamodb:ap-northeast-2:123456789012:table/"
                "capstone-gallery-research-photos/stream/2026-10-28T10:00:00.000"
            ),
            "dynamodb": {
                "ApproximateCreationDateTime": 1793181600,
                "OldImage": {"visibility": {"S": "PRIVATE"}},
                "NewImage": {"visibility": {"S": "MEMBERS"}},
            },
        }

        result = archiver.handler({"Records": [record]}, None)

        self.assertEqual(result, {"archivedRecords": 1})
        self.assertEqual(len(fake_s3.calls), 1)
        call = fake_s3.calls[0]
        self.assertEqual(call["Bucket"], "research-audit-test")
        self.assertTrue(call["Key"].startswith("dynamodb-streams/capstone-gallery-research-photos/"))
        self.assertTrue(call["Key"].endswith("/event-123.json"))
        self.assertEqual(call["ServerSideEncryption"], "AES256")
        archived = json.loads(call["Body"])
        self.assertEqual(archived["dynamodb"]["OldImage"], record["dynamodb"]["OldImage"])
        self.assertEqual(archived["dynamodb"]["NewImage"], record["dynamodb"]["NewImage"])


if __name__ == "__main__":
    unittest.main()
