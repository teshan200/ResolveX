import ballerina/test;
import ballerina/time;

const FIRST = "11111111-1111-1111-1111-111111111111";
const SECOND = "22222222-2222-2222-2222-222222222222";

@test:Config
function bothTimersStartWhenTheTicketIsAssigned() returns error? {
    Timers timers = check timersAfter(event(ASSIGNED));
    test:assertEquals(nextDeadline(timers), {deadline: CLAIM, dueAt: check time:utcFromString("2027-01-01T10:15:00Z")});
}

@test:Config
function claimingLeavesTheResolveDeadline() returns error? {
    Timers timers = check timersAfter(event(ASSIGNED), event(CLAIMED));
    test:assertEquals(nextDeadline(timers), {
        deadline: RESOLVE,
        dueAt: check time:utcFromString("2027-01-01T10:45:00Z")
    });
}

@test:Config
function theResolveDeadlineFollowsAMissedClaim() returns error? {
    Timers missedClaim = withoutDeadline(check timersAfter(event(ASSIGNED)), CLAIM);
    test:assertEquals(nextDeadline(missedClaim)?.deadline, RESOLVE);
    test:assertEquals(nextDeadline(withoutDeadline(missedClaim, RESOLVE)), ());
}

@test:Config
function nothingIsLeftAfterTheTurnEnded() returns error? {
    test:assertEquals(afterEvent(check timersAfter(event(ASSIGNED)), event(ENDED)), ());
}

@test:Config
function theSameEventTwiceChangesNothing() returns error? {
    Timers once = check timersAfter(event(ASSIGNED), event(CLAIMED));
    test:assertEquals(afterEvent(once, event(CLAIMED)), once);
    test:assertEquals(afterEvent(once, event(ASSIGNED)), once);
    test:assertEquals(afterEvent((), event(ENDED)), ());
}

@test:Config
function theNextEmployeeGetsNewTimers() returns error? {
    Timers first = check timersAfter(event(ASSIGNED), event(CLAIMED));
    Timers? second = check afterEvent(check afterEvent(first, event(ENDED)), event(ASSIGNED, SECOND));
    test:assertEquals(second?.assignmentId, SECOND);
    test:assertEquals(second?.claimDone, false);
}

@test:Config
function aLateEventOfThePreviousEmployeeIsIgnored() returns error? {
    Timers second = check timersAfter(event(ASSIGNED, SECOND));
    test:assertEquals(afterEvent(second, event(ENDED, FIRST)), second);
    test:assertEquals(afterEvent(second, event(CLAIMED, FIRST)), second);
}

@test:Config
function aClaimWithoutTheEarlierEventStillStartsTheResolveTimer() returns error? {
    test:assertEquals(nextDeadline(check timersAfter(event(CLAIMED)))?.deadline, RESOLVE);
}

@test:Config
function aDeadlineIsNeverReportedTooEarly() returns error? {
    time:Utc due = check time:utcFromString("2027-01-01T10:15:00.000500Z");
    test:assertEquals(secondsUntil(due, check time:utcFromString("2027-01-01T10:15:00Z")), 1d);
    test:assertEquals(secondsUntil(due, check time:utcFromString("2027-01-01T10:16:00Z")), 0d);
}

@test:Config
function anEscalatedTicketHasNoDeadlineLeft() returns error? {
    Timers timers = check timersAfter(event(ASSIGNED));
    test:assertEquals(nextDeadline(afterOutcome(timers, CLAIM, ESCALATED, timers.claimDueAt, 60)), ());
    test:assertEquals(nextDeadline(afterOutcome(timers, CLAIM, AT_THE_TOP, timers.claimDueAt, 60)), ());
}

@test:Config
function aTicketClaimedAtTheLastMomentKeepsTheResolveDeadline() returns error? {
    Timers timers = check timersAfter(event(ASSIGNED));
    test:assertEquals(nextDeadline(afterOutcome(timers, CLAIM, NOT_NEEDED, timers.claimDueAt, 60)),
            {deadline: RESOLVE, dueAt: timers.resolveDueAt});
}

@test:Config
function anEscalationThatFailedIsTriedAgain() returns error? {
    Timers timers = check timersAfter(event(ASSIGNED));
    time:Utc now = timers.claimDueAt;
    Timers once = afterOutcome(timers, CLAIM, NOBODY_AVAILABLE, now, 60);
    test:assertEquals(nextDeadline(once), {deadline: CLAIM, dueAt: time:utcAddSeconds(now, 60)});
    Timers twice = afterOutcome(once, CLAIM, error("down"), now, 60);
    test:assertEquals(nextDeadline(twice), {deadline: CLAIM, dueAt: time:utcAddSeconds(now, 120)});
    // Claimed while it was waiting.
    Timers? claimed = check afterEvent(twice, event(CLAIMED));
    test:assertEquals(claimed is Timers ? nextDeadline(claimed) : (), {deadline: RESOLVE, dueAt: timers.resolveDueAt});
}

@test:Config
function theWaitBetweenTriesHasALimit() {
    test:assertEquals(from int tries in 0 ... 5
        select retryDelay(tries, 60), [60d, 120d, 240d, 480d, 900d, 900d]);
}

isolated function event(SlaEventKind kind, string assignmentId = FIRST) returns SlaEvent => {
    kind,
    assignmentId,
    claimDueAt: "2027-01-01T10:15:00Z",
    resolveDueAt: "2027-01-01T10:45:00Z"
};

isolated function timersAfter(SlaEvent... events) returns Timers|error {
    Timers? timers = ();
    foreach SlaEvent event in events {
        timers = check afterEvent(timers, event);
    }
    return timers ?: error("No timers");
}
