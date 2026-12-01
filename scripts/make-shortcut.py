#!/usr/bin/env python3
"""Builds "MHealth Sync.shortcut" for iOS. macOS only (signing uses the `shortcuts` CLI).

Usage: python3 scripts/make-shortcut.py [server-url]
On import, iOS asks for the server URL and the INGEST_TOKEN.
"""
import plistlib, subprocess, sys, uuid, os, tempfile

SERVER = sys.argv[1] if len(sys.argv) > 1 else "http://192.168.1.10:8080"
OUT = "MHealth Sync.shortcut"
OBJ = "￼"  # placeholder char that marks a variable inside a text field


def text(*parts):
    """Text field from literal strings and variable dicts."""
    s, att = "", {}
    for p in parts:
        if isinstance(p, str):
            s += p
        else:
            att[f"{{{len(s)}, 1}}"] = p
            s += OBJ
    return {"Value": {"string": s, "attachmentsByRange": att}, "WFSerializationType": "WFTextTokenString"}


def out(uid, name, *aggr):
    return {"Type": "ActionOutput", "OutputUUID": uid, "OutputName": name, "Aggrandizements": list(aggr)}


def prop(name):
    return {"Type": "WFPropertyVariableAggrandizement", "PropertyName": name}


ISO = {"Type": "WFDateFormatVariableAggrandizement", "WFDateFormatStyle": "ISO 8601", "WFISO8601IncludeTime": True}


def field(key, value):
    return {"WFItemType": 0, "WFKey": text(key), "WFValue": value}


def dictionary(*items):
    return {"Value": {"WFDictionaryFieldValueItems": list(items)}, "WFSerializationType": "WFDictionaryFieldValue"}


def find_health(uid, name, hk_type, group_by=None):
    p = {
        "UUID": uid, "CustomOutputName": name,
        "WFContentItemFilter": {"Value": {
            "WFActionParameterFilterPrefix": 1,
            "WFContentPredicateBoundedDate": False,
            "WFActionParameterFilterTemplates": [
                {"Operator": 4, "Property": "Type", "Removable": False,
                 "Values": {"Enumeration": {"Value": hk_type, "WFSerializationType": "WFStringSubstitutableState"}}},
                # Operator 1001 = "is in the last", Unit 16 = days (NSCalendarUnitDay)
                {"Operator": 1001, "Property": "Start Date", "Removable": True, "Values": {"Number": 2, "Unit": 16}},
            ]}, "WFSerializationType": "WFContentPredicateTableTemplate"},
    }
    if group_by:
        p["WFHKSampleFilteringGroupBy"] = group_by
        p["WFHKSampleFilteringFillMissing"] = False
    return {"WFWorkflowActionIdentifier": "is.workflow.actions.filter.health.quantity", "WFWorkflowActionParameters": p}


def columns(prefix, uid, name):
    return [
        field(f"{prefix}_start", text(out(uid, name, prop("Start Date"), ISO))),
        field(f"{prefix}_end", text(out(uid, name, prop("End Date"), ISO))),
        field(f"{prefix}_value", text(out(uid, name, prop("Value")))),
        field(f"{prefix}_source", text(out(uid, name, prop("Source")))),
    ]


u = {k: str(uuid.uuid4()).upper() for k in ["server", "token", "steps", "sleep"]}


def post(*fields):
    return {"WFWorkflowActionIdentifier": "is.workflow.actions.downloadurl", "WFWorkflowActionParameters": {
        "WFURL": text(out(u["server"], "Server"), "/api/ingest"),
        "WFHTTPMethod": "POST",
        "WFHTTPBodyType": "JSON",
        "ShowHeaders": True,
        "WFHTTPHeaders": dictionary(field("Authorization", text("Bearer ", out(u["token"], "Token")))),
        "WFJSONValues": dictionary(field("via", text("Shortcuts")), *fields),
    }}


# Steps are sent before sleep is queried: Find Health Samples raises "No Samples Found" when there is
# no sleep data, which stops the shortcut, and Shortcuts has no try/catch. This way steps always land.
actions = [
    {"WFWorkflowActionIdentifier": "is.workflow.actions.gettext",
     "WFWorkflowActionParameters": {"UUID": u["server"], "CustomOutputName": "Server", "WFTextActionText": SERVER}},
    {"WFWorkflowActionIdentifier": "is.workflow.actions.gettext",
     "WFWorkflowActionParameters": {"UUID": u["token"], "CustomOutputName": "Token", "WFTextActionText": "PASTE_INGEST_TOKEN"}},
    find_health(u["steps"], "Steps", "Steps", group_by="Hour"),
    post(*columns("steps", u["steps"], "Steps")),
    find_health(u["sleep"], "Sleep", "Sleep Analysis"),
    post(*columns("sleep", u["sleep"], "Sleep")),
]

shortcut = {
    "WFWorkflowClientVersion": "2302.0.4",
    "WFWorkflowMinimumClientVersion": 900,
    "WFWorkflowMinimumClientVersionString": "900",
    "WFWorkflowIcon": {"WFWorkflowIconStartColor": 4282601983, "WFWorkflowIconGlyphNumber": 59511},
    "WFWorkflowTypes": [],
    "WFWorkflowInputContentItemClasses": [],
    "WFWorkflowOutputContentItemClasses": [],
    "WFWorkflowHasShortcutInputVariables": False,
    "WFWorkflowImportQuestions": [
        {"ActionIndex": 0, "Category": "Parameter", "Parameter": "WFTextActionText",
         "Text": "MHealth server URL (no trailing slash)", "DefaultValue": SERVER},
        {"ActionIndex": 1, "Category": "Parameter", "Parameter": "WFTextActionText",
         "Text": "INGEST_TOKEN", "DefaultValue": ""},
    ],
    "WFWorkflowActions": actions,
}

with tempfile.TemporaryDirectory() as tmp:
    raw = os.path.join(tmp, "unsigned.shortcut")
    with open(raw, "wb") as f:
        plistlib.dump(shortcut, f, fmt=plistlib.FMT_BINARY)
    subprocess.run(["shortcuts", "sign", "--mode", "anyone", "--input", raw, "--output", OUT], check=True)
print(f"wrote {OUT}")
