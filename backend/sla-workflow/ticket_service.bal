import ballerina/http;

// Choosing the next employee can take a while, because ticket-service asks org-service and ai-service.
final http:Client ticketService = check new (ticketServiceUrl, httpVersion = http:HTTP_1_1, timeout = 30);

// What ticket-service did about a deadline that passed.
enum Outcome {
    // Someone at a higher level has the ticket now.
    ESCALATED,
    // The ticket was claimed, resolved or moved on in the meantime.
    NOT_NEEDED,
    // There are levels above, but nobody there is available now.
    NOBODY_AVAILABLE,
    // There is no level above. The ticket stays with this person, overdue.
    AT_THE_TOP
}

type DeadlineAnswer record {
    Outcome outcome;
};

# Asks ticket-service to escalate a ticket. Safe to repeat: a deadline that no longer matters changes nothing there.
#
# + ticket - The ticket
# + assignmentId - The turn of the employee who has it
# + missed - The deadline that passed
# + return - What was done, or an error when ticket-service could not do it now
isolated function askToEscalate(WatchedTicket ticket, string assignmentId, Deadline missed) returns Outcome|error {
    DeadlineAnswer answer = check ticketService->/internal/v1/tenants/[ticket.tenantId]/tickets/[ticket.trackingCode]/
            deadline\-passed.post({assignmentId, missed}, {[INTERNAL_KEY_HEADER]: internalApiKey});
    return answer.outcome;
}
