import ballerina/crypto;
import ballerina/http;
import ballerina/log;

const INTERNAL_KEY_HEADER = "X-Internal-Key";

# Lets through only a caller that knows the shared internal key.
isolated service class InternalKeyInterceptor {
    *http:RequestInterceptor;

    isolated resource function 'default [string... path](http:RequestContext context, http:Request request)
            returns http:NextService|http:Response|error? {
        string|http:HeaderNotFoundError sent = request.getHeader(INTERNAL_KEY_HEADER);
        if sent is string && isInternalKey(sent) {
            return context.next();
        }
        log:printWarn("Rejected an internal call without the right key", method = request.method);
        return errorResponse(401, "Authentication required");
    }
}

// With no key configured nothing is accepted. The hashes are compared, so the time it takes tells nothing about the key.
isolated function isInternalKey(string sent, string key = internalApiKey) returns boolean {
    return key != "" && crypto:hashSha256(sent.toBytes()) == crypto:hashSha256(key.toBytes());
}
