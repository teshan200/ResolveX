import ballerina/lang.runtime;
import ballerina/log;
import ballerina/time;
import ballerina/workflow;

// How long a workflow stays after the last employee's turn has ended. When a ticket is escalated, the next employee
// follows within seconds. If it takes longer, a new workflow starts under the same tracking code.
const decimal STAY_SECONDS = 600;

type WatchedTicket record {|
    string tenantId;
    string trackingCode;
    // Kept with the workflow, so a changed setting does not disturb the ones that are running.
    decimal retryAfter = firstRetrySeconds;
|};

# Runs the SLA timers of one ticket, for every employee who has it. Its id is the tracking code of the ticket.
# Temporal keeps the timers, so they go on when this service is restarted.
#
# + ctx - Given by the workflow engine
# + ticket - The ticket to watch
# + events - What ticket-service tells about the ticket
# + return - An error when the workflow was stopped from outside
@display {label: "SLA timers of a ticket"}
@workflow:Workflow
function watchTicket(workflow:Context ctx, WatchedTicket ticket, record {|future<SlaEvent> change;|} events)
        returns error? {
    Timers? timers = ();
    // The turns that are over. An event about one of them is late and must not start its timers again.
    string[] ended = [];
    while true {
        NextDeadline? next = timers is Timers ? nextDeadline(timers) : ();
        SlaEvent? event = ();
        if timers is Timers && next is () {
            // No deadline is left for this employee, so only an event can change something.
            [SlaEvent] received = check ctx->await([events.change]);
            event = received[0];
        } else {
            time:Utc until = next is NextDeadline ? next.dueAt : time:utcAddSeconds(ctx.currentTime(), STAY_SECONDS);
            decimal seconds = secondsUntil(until, ctx.currentTime());
            if seconds > 0d {
                [SlaEvent]|error received = ctx->await([events.change], timeout = {seconds});
                if received is [SlaEvent] {
                    event = received[0];
                } else if secondsUntil(until, ctx.currentTime()) > 0d {
                    // Not the end of the waiting time but a real problem.
                    return received;
                }
            }
        }

        if event is SlaEvent {
            if ended.indexOf(event.assignmentId) is () {
                timers = check afterEvent(timers, event);
                if event.kind == ENDED {
                    ended.push(event.assignmentId);
                }
            }
            continue;
        }
        if timers is () || next is () {
            return;
        }
        Outcome|error outcome = ctx->callActivity(deadlinePassed, {
            "ticket": ticket,
            "assignmentId": timers.assignmentId,
            "missed": next.deadline
        });
        timers = afterOutcome(timers, next.deadline, outcome, ctx.currentTime(), ticket.retryAfter);
    }
}

# Called when an employee did not claim or resolve a ticket in time. ticket-service then gives it to someone at a
# higher level.
#
# + ticket - The ticket
# + assignmentId - The turn of the employee who has it
# + missed - The deadline that passed
# + return - What was done, or an error when it has to be tried again
@workflow:Activity
isolated function deadlinePassed(WatchedTicket ticket, string assignmentId, Deadline missed) returns Outcome|error {
    Outcome|error outcome = askToEscalate(ticket, assignmentId, missed);
    if outcome is error {
        log:printWarn("A deadline passed, but ticket-service could not escalate. It is tried again.",
                trackingCode = ticket.trackingCode, missed = missed, reason = outcome.message());
    } else {
        log:printInfo("A deadline passed", trackingCode = ticket.trackingCode, missed = missed, outcome = outcome);
    }
    return outcome;
}

# Hands an event to the workflow of the ticket, and starts the workflow when there is none.
#
# + ticket - The ticket
# + event - What happened to it
# + return - An error when the workflow engine did not take it. It can then be sent again
isolated function tellWorkflow(WatchedTicket ticket, SlaEvent event) returns error? {
    if event.kind != ENDED {
        _ = check workflow:runWithId(watchTicket, ticket.trackingCode, ticket, ifRunning = workflow:USE_EXISTING);
    }
    error? result = workflow:sendData(watchTicket, ticket.trackingCode, "change", event);
    if result is workflow:InstanceNotFoundError && event.kind == ENDED {
        // No workflow, so no timer to stop.
        return;
    }
    return result;
}

// How long ticket-service waits for an answer. It sends the event again later.
const decimal ANSWER_WITHIN_SECONDS = 5;

type Told record {|
    error? problem;
|};

# The same as `tellWorkflow`, but never takes long. Without Temporal the workflow engine keeps trying for a while.
#
# + ticket - The ticket
# + event - What happened to it
# + return - An error when the event must be sent again
isolated function tellWorkflowInTime(WatchedTicket & readonly ticket, SlaEvent & readonly event) returns error? {
    worker telling returns Told {
        return {problem: tellWorkflow(ticket, event)};
    }
    worker waiting returns Told {
        runtime:sleep(ANSWER_WITHIN_SECONDS);
        return {problem: error("The workflow engine did not answer in time")};
    }
    Told told = wait telling | waiting;
    return told.problem;
}
