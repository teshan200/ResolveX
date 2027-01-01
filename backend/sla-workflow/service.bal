import ballerina/http;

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
}
