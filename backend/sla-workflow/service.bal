import ballerina/http;
import ballerina/log;
import ballerina/time;

final string:RegExp UUID = re `[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}`;

final string:RegExp TRACKING_CODE = re `RX-[A-HJ-NP-Z2-9]{8}`;

listener http:Listener httpListener = new (port);

# Tells that the service is running, at the same address as in the other services.
service /actuator on httpListener {
    isolated resource function get health() returns record {|string status;|} {
        return {status: "UP"};
    }
}

# Calls from other ResolveX services. Every path needs the shared internal key.
isolated service http:InterceptableService /internal/v1 on httpListener {
    public isolated function createInterceptors() returns [ErrorInterceptor, InternalKeyInterceptor] {
        return [new ErrorInterceptor(), new InternalKeyInterceptor()];
    }

    // Something happened to a ticket that the timers must know. Answers once the workflow engine has it.
    isolated resource function post tenants/[string tenantId]/tickets/[string trackingCode]/sla\-events(SlaEvent event)
            returns http:Accepted|http:Response {
        if !isValid(tenantId, trackingCode, event) {
            return errorResponse(400, "The request is not valid");
        }
        error? result = tellWorkflowInTime({tenantId, trackingCode}, event.cloneReadOnly());
        if result is error {
            log:printError("Could not hand an event to the workflow", result, trackingCode = trackingCode,
                    kind = event.kind);
            return errorResponse(503, "The SLA timers cannot be reached right now");
        }
        return http:ACCEPTED;
    }
}

isolated function isValid(string tenantId, string trackingCode, SlaEvent event) returns boolean {
    return UUID.isFullMatch(tenantId) && TRACKING_CODE.isFullMatch(trackingCode) && UUID.isFullMatch(event.assignmentId)
        && time:utcFromString(event.claimDueAt) is time:Utc && time:utcFromString(event.resolveDueAt) is time:Utc;
}
