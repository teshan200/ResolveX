import ballerina/time;

# What ticket-service tells about the employee who has a ticket.
enum SlaEventKind {
    # The employee got the ticket. Both timers start.
    ASSIGNED,
    # The employee claimed it. The claim timer stops.
    CLAIMED,
    # It was resolved or escalated. Both timers stop.
    ENDED
}

enum Deadline {
    CLAIM,
    RESOLVE
}

// The times are in UTC, for example 2027-01-01T10:15:00Z.
type SlaEvent record {
    SlaEventKind kind;
    string assignmentId;
    string claimDueAt;
    string resolveDueAt;
};

// The timers of the employee who has the ticket now.
type Timers record {|
    string assignmentId;
    time:Utc claimDueAt;
    time:Utc resolveDueAt;
    // The employee claimed the ticket, or the time for it has passed.
    boolean claimDone = false;
    // The time to resolve it has passed.
    boolean resolveDone = false;
|};

type NextDeadline record {|
    Deadline deadline;
    time:Utc dueAt;
|};

// The timers after an event, or nothing when nobody has the ticket any more. The same event can arrive twice, and
// then changes nothing the second time.
isolated function afterEvent(Timers? timers, SlaEvent event) returns Timers?|error {
    boolean isCurrent = timers is Timers && timers.assignmentId == event.assignmentId;
    if event.kind == ASSIGNED {
        return isCurrent ? timers : newTimers(event);
    }
    if event.kind == ENDED {
        return isCurrent ? () : timers;
    }
    if timers is () {
        // The earlier event is unknown here. This one holds all that is needed.
        return withoutDeadline(check newTimers(event), CLAIM);
    }
    return isCurrent ? withoutDeadline(timers, CLAIM) : timers;
}

isolated function newTimers(SlaEvent event) returns Timers|error {
    return {
        assignmentId: event.assignmentId,
        claimDueAt: check time:utcFromString(event.claimDueAt),
        resolveDueAt: check time:utcFromString(event.resolveDueAt)
    };
}

// The timers once a deadline no longer matters: it was met, or it has passed.
isolated function withoutDeadline(Timers timers, Deadline deadline) returns Timers {
    Timers result = timers.clone();
    result.claimDone = true;
    result.resolveDone = result.resolveDone || deadline == RESOLVE;
    return result;
}

// The deadline to wait for, or nothing when both are over.
isolated function nextDeadline(Timers timers) returns NextDeadline? {
    if timers.resolveDone {
        return ();
    }
    return timers.claimDone ? {deadline: RESOLVE, dueAt: timers.resolveDueAt}
        : {deadline: CLAIM, dueAt: timers.claimDueAt};
}

// In whole seconds, rounded up, so a deadline is never reported too early.
isolated function secondsUntil(time:Utc dueAt, time:Utc now) returns decimal {
    decimal seconds = time:utcDiffSeconds(dueAt, now).ceiling();
    return seconds > 0d ? seconds : 0d;
}
