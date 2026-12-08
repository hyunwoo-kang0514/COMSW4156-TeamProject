"""Verify the deployed StudyMate API using isolated demo data. AI-assisted with OpenAI Codex."""
import json
import uuid
from urllib.error import HTTPError
from urllib.request import Request, urlopen

BASE = "https://studymate-api-1049323201647.us-east1.run.app/api"


def call(path, expected, body=None, key=None):
    headers = {"Content-Type": "application/json"}
    if key:
        headers["X-API-KEY"] = key
    data = json.dumps(body).encode() if body is not None else None
    req = Request(BASE + path, data=data, headers=headers)
    try:
        response = urlopen(req, timeout=60)
    except HTTPError as error:
        response = error
    with response:
        status = response.status
        raw = response.read().decode()
    if status != expected:
        raise RuntimeError(f"{req.get_method()} {path}: expected {expected}, got {status}")
    print(f"{req.get_method()} {path} -> {status}", flush=True)
    if status >= 400 or path == "/health":
        return raw
    return json.loads(raw)


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


def main():
    course = "GCP-" + uuid.uuid4().hex[:12]
    print(f"Test course: {course}", flush=True)
    check(call("/health", 200) == "StudyMate API is running", "Unexpected health response")

    def register(role):
        student_id = f"{course}-{role}"
        return call("/students", 201, {
            "studentId": student_id, "name": "Deployment Test " + role,
            "email": student_id + "@example.com", "school": "Columbia",
            "major": "Computer Science", "year": 1,
        })

    owner, member, visitor = (register(role) for role in ("owner", "member", "visitor"))
    check(len({student["apiKey"] for student in (owner, member, visitor)}) == 3,
          "Registrations must issue distinct keys")
    slot = {"day": "MONDAY", "startTime": "14:00", "endTime": "16:00"}
    group = {"creatorStudentId": owner["id"], "name": course, "course": course,
             "maxMembers": 2, "meetingMode": "ONLINE", "studyStyles": ["DISCUSSION"],
             "schedules": [slot]}
    call("/groups", 400, {**group, "maxMembers": 1}, owner["apiKey"])
    created = call("/groups", 200, group, owner["apiKey"])
    group_id = created["groupId"]
    print(f"Group ID: {group_id}", flush=True)

    def membership(response, *students):
        expected = sorted(student["studentId"] for student in students)
        check(response["groupId"] == group_id and response["numMembers"] == len(expected)
              and sorted(response["memberIds"]) == expected, "Unexpected group membership")

    membership(created, owner)
    find_path = "/find?studentId=" + str(member["id"])
    call(find_path, 401, key="invalid-demo-key")
    call("/find?studentId=-1", 404, key=member["apiKey"])
    call(find_path, 400, key=member["apiKey"])
    call("/", 201, {"id": member["id"], "course": course, "meetingMode": "ONLINE",
                    "preferredGroupSize": 2, "studyStyles": ["DISCUSSION"],
                    "availableTimes": [slot]}, member["apiKey"])

    def read_group():
        matches = call(find_path, 200, key=member["apiKey"])
        matching = [item for item in matches if item["groupId"] == group_id]
        check(len(matching) == 1, "Expected the created group in a separate find request")
        return matching[0]

    membership(read_group(), owner)
    join = {"studentId": member["id"], "groupId": group_id}
    call("/join", 401, join, "invalid-demo-key")
    membership(call("/join", 200, join, member["apiKey"]), owner, member)
    membership(call("/join", 200, join, member["apiKey"]), owner, member)
    call("/join", 400, {"studentId": visitor["id"], "groupId": group_id}, visitor["apiKey"])
    membership(call("/leave", 200, join, member["apiKey"]), owner)
    membership(read_group(), owner)
    print("PASS: second client read back the group after creation and leave.")


if __name__ == "__main__":
    main()
