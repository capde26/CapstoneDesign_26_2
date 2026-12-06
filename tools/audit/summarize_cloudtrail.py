#!/usr/bin/env python3
"""Print only safe correlation fields from downloaded CloudTrail JSON(.gz) files."""
import argparse
import gzip
import hashlib
import json
from pathlib import Path


def summarize(record):
    if record.get("eventSource") != "s3.amazonaws.com":
        return None
    params = record.get("requestParameters") or {}
    key = params.get("key")
    return {
        "eventTime": record.get("eventTime"),
        "eventName": record.get("eventName"),
        "requestID": record.get("requestID"),
        "eventID": record.get("eventID"),
        "errorCode": record.get("errorCode"),
        "objectKeyHash": hashlib.sha256(key.encode("utf-8")).hexdigest()
        if isinstance(key, str) else None,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("files", nargs="+", type=Path)
    args = parser.parse_args()
    for path in args.files:
        opener = gzip.open if path.suffix == ".gz" else open
        with opener(path, "rt", encoding="utf-8") as source:
            records = json.load(source).get("Records", [])
        for record in records:
            result = summarize(record)
            if result is not None:
                print(json.dumps(result, ensure_ascii=True))


if __name__ == "__main__":
    main()
