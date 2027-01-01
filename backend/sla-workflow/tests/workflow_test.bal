import ballerina/http;
import ballerina/lang.runtime;
import ballerina/test;
import ballerina/time;

const TENANT = "33333333-3333-3333-3333-333333333333";

@test:Config
function aTicketNobodyClaimsIsEscalatedOnce() returns error? {
    check send("RX-AAAAAAAA", ASSIGNED, FIRST, 1, 2);
    assertMissed("RX-AAAAAAAA", 4, [FIRST, CLAIM]);
}

@test:Config
function aClaimedTicketOnlyMissesTheResolveDeadline() returns error? {
    check send("RX-BBBBBBBB", ASSIGNED, FIRST, 2, 3);
    check send("RX-BBBBBBBB", CLAIMED, FIRST, 2, 3);
    assertMissed("RX-BBBBBBBB", 5, [FIRST, RESOLVE]);
}

@test:Config
function afterAnEscalationOnlyTheNextEmployeeIsTimed() returns error? {
    check send("RX-CCCCCCCC", ASSIGNED, FIRST, 1, 2);
    check send("RX-CCCCCCCC", ENDED, FIRST, 1, 2);
    check send("RX-CCCCCCCC", ASSIGNED, SECOND, 2, 60);
    // Arrives a second time, too late.
    check send("RX-CCCCCCCC", ASSIGNED, FIRST, 1, 2);
    assertMissed("RX-CCCCCCCC", 4, [SECOND, CLAIM]);
}

@test:Config
function anEventThatArrivesTwiceIsAccepted() returns error? {
    check send("RX-DDDDDDDD", ASSIGNED, FIRST, 1, 60);
    check send("RX-DDDDDDDD", ASSIGNED, FIRST, 1, 60);
    assertMissed("RX-DDDDDDDD", 3, [FIRST, CLAIM]);
}

@test:Config
function theEndOfAnUnknownTicketIsAccepted() returns error? {
    check send("RX-EEEEEEEE", ENDED, FIRST, 2, 3);
}

@test:Config
function itIsTriedAgainWhenNobodyIsAvailableOrTicketServiceFails() returns error? {
    answer("RX-GGGGGGGG", "NOBODY_AVAILABLE", "ERROR");
    check send("RX-GGGGGGGG", ASSIGNED, FIRST, 1, 60);
    // Tried at once, after 1 second and after 2 more.
    assertMissed("RX-GGGGGGGG", 7, [FIRST, CLAIM], [FIRST, CLAIM], [FIRST, CLAIM]);
}

@test:Config
function atTheTopBothDeadlinesAreOver() returns error? {
    answer("RX-HHHHHHHH", "AT_THE_TOP");
    check send("RX-HHHHHHHH", ASSIGNED, FIRST, 1, 2);
    assertMissed("RX-HHHHHHHH", 4, [FIRST, CLAIM]);
}

@test:Config
function aClaimThatTicketServiceKnowsFirstLeavesTheResolveDeadline() returns error? {
    answer("RX-JJJJJJJJ", "NOT_NEEDED");
    check send("RX-JJJJJJJJ", ASSIGNED, FIRST, 1, 2);
    assertMissed("RX-JJJJJJJJ", 4, [FIRST, CLAIM], [FIRST, RESOLVE]);
}

@test:Config
function wrongEventsAreRefused() returns error? {
    check assertError(check post("RX-10OI0000", eventJson()), 400, "The request is not valid");
    check assertError(check post("RX-FFFFFFFF", eventJson(kind = "LOST")), 400, "The request is not valid");
    check assertError(check post("RX-FFFFFFFF", eventJson(assignmentId = "1")), 400, "The request is not valid");
    check assertError(check post("RX-FFFFFFFF", eventJson(claimDueAt = "soon")), 400, "The request is not valid");
}

@test:Config
function eventsNeedTheInternalKey() returns error? {
    http:Response response = check testClient->/internal/v1/tenants/[TENANT]/tickets/["RX-FFFFFFFF"]/sla\-events.post({});
    check assertError(response, 401, "Authentication required");
}

function eventJson(string kind = "ASSIGNED", string assignmentId = FIRST, string claimDueAt = "2027-01-01T10:15:00Z")
        returns json => {kind, assignmentId, claimDueAt, resolveDueAt: "2027-01-01T10:45:00Z"};

function post(string trackingCode, json body) returns http:Response|error {
    return testClient->/internal/v1/tenants/[TENANT]/tickets/[trackingCode]/sla\-events.post(body,
        {[INTERNAL_KEY_HEADER]: TEST_KEY});
}

function send(string trackingCode, SlaEventKind kind, string assignmentId, decimal claimIn, decimal resolveIn)
        returns error? {
    time:Utc now = time:utcNow();
    http:Response response = check post(trackingCode, {
        kind,
        assignmentId,
        claimDueAt: time:utcToString(time:utcAddSeconds(now, claimIn)),
        resolveDueAt: time:utcToString(time:utcAddSeconds(now, resolveIn))
    });
    test:assertEquals(response.statusCode, 202);
}

// Waits, then checks which deadlines were reported, in order.
function assertMissed(string trackingCode, decimal afterSeconds, [string, Deadline]... expected) {
    runtime:sleep(afterSeconds);
    test:assertEquals(reportedOf(trackingCode), from [string, Deadline] [assignmentId, missed] in expected
        select [trackingCode, assignmentId, missed]);
}

isolated [string, string, Deadline][] reported = [];

// What ticket-service answers for a ticket, one after the other. After that, and for other tickets: ESCALATED.
isolated map<string[]> answers = {};

isolated function answer(string trackingCode, string... outcomes) {
    lock {
        answers[trackingCode] = outcomes.clone();
    }
}

// Stands in for ticket-service.
service /internal/v1 on new http:Listener(18084) {
    isolated resource function post tenants/[string tenantId]/tickets/[string trackingCode]/deadline\-passed(
            @http:Header {name: INTERNAL_KEY_HEADER} string key,
            record {|string assignmentId; Deadline missed;|} body) returns json|http:ServiceUnavailable {
        if key != TEST_KEY || tenantId != TENANT {
            return http:SERVICE_UNAVAILABLE;
        }
        lock {
            reported.push([trackingCode, body.assignmentId, body.missed]);
        }
        string outcome = "ESCALATED";
        lock {
            string[] left = answers[trackingCode] ?: [];
            if left.length() > 0 {
                outcome = left.shift();
            }
        }
        return outcome == "ERROR" ? http:SERVICE_UNAVAILABLE : {outcome, assignmentId: body.assignmentId};
    }
}

isolated function reportedOf(string trackingCode) returns [string, string, Deadline][] {
    lock {
        return (from [string, string, Deadline] entry in reported
            where entry[0] == trackingCode
            select entry).clone();
    }
}
