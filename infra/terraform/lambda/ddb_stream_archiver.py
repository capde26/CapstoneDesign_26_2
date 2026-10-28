"""Archive DynamoDB stream change records for the isolated research environment."""

import json
import os
from datetime import datetime, timezone

import boto3


s3 = boto3.client("s3")
AUDIT_BUCKET = os.environ["AUDIT_BUCKET"]


def handler(event, _context):
    for record in event.get("Records", []):
        event_source_arn = record.get("eventSourceARN", "")
        table_name = event_source_arn.split(":table/")[-1].split("/stream/")[0]
        event_time = record.get("dynamodb", {}).get("ApproximateCreationDateTime")
        timestamp = datetime.fromtimestamp(event_time, timezone.utc) if event_time else datetime.now(timezone.utc)
        event_id = record["eventID"]
        key = (
            f"dynamodb-streams/{table_name}/{timestamp:%Y/%m/%d/%H}/"
            f"{event_id}.json"
        )

        s3.put_object(
            Bucket=AUDIT_BUCKET,
            Key=key,
            Body=json.dumps(record, separators=(",", ":"), sort_keys=True).encode("utf-8"),
            ContentType="application/json",
            ServerSideEncryption="AES256",
        )

    return {"archivedRecords": len(event.get("Records", []))}
