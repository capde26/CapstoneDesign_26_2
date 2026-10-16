import hashlib
import unittest
from summarize_cloudtrail import summarize


class AuditSummaryTest(unittest.TestCase):
    def test_only_safe_fields_are_exposed_and_hash_matches_app(self):
        key = "user/photo"
        result = summarize({
            "eventSource": "s3.amazonaws.com", "eventName": "GetObject",
            "requestID": "request-123", "requestParameters": {
                "key": key, "Authorization": "Bearer secret",
                "url": "https://bucket/key?X-Amz-Signature=secret",
            }, "userIdentity": {"accessKeyId": "secret"},
        })
        self.assertEqual(result["objectKeyHash"], hashlib.sha256(key.encode()).hexdigest())
        self.assertNotIn("secret", str(result))
        self.assertNotIn(key, str(result))
        self.assertEqual(result["requestID"], "request-123")

    def test_non_s3_events_are_not_printed(self):
        self.assertIsNone(summarize({"eventSource": "ssm.amazonaws.com"}))

    def test_missing_key_is_not_mistaken_for_an_object_read(self):
        self.assertIsNone(summarize({"eventSource": "s3.amazonaws.com"})["objectKeyHash"])


if __name__ == "__main__":
    unittest.main()
