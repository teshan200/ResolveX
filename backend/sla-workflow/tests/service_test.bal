import ballerina/http;
import ballerina/test;

const TEST_KEY = "made-up-key-for-tests";

final http:Client testClient = check new ("http://localhost:18088");

@test:Config
function healthNeedsNoKey() returns error? {
    http:Response response = check testClient->/actuator/health;
    test:assertEquals(response.statusCode, 200);
    test:assertEquals(check response.getJsonPayload(), {status: "UP"});
}

@test:Config
function internalCallWithoutKeyIsRefused() returns error? {
    http:Response response = check testClient->/internal/v1/anything;
    check assertError(response, 401, "Authentication required");
}

@test:Config
function internalCallWithWrongKeyIsRefused() returns error? {
    http:Response response = check testClient->/internal/v1/anything({[INTERNAL_KEY_HEADER]: "wrong"});
    check assertError(response, 401, "Authentication required");
}

@test:Config
function unknownPathWithKeyIsNotFound() returns error? {
    http:Response response = check testClient->/internal/v1/anything({[INTERNAL_KEY_HEADER]: TEST_KEY});
    check assertError(response, 404, "Not found");
}

@test:Config
function nothingIsAcceptedWhileNoKeyIsConfigured() {
    test:assertFalse(isInternalKey("", ""));
    test:assertFalse(isInternalKey("anything", ""));
}

function assertError(http:Response response, int status, string message) returns error? {
    test:assertEquals(response.statusCode, status);
    test:assertEquals(check response.getJsonPayload(), {status, message, errors: {}});
}
