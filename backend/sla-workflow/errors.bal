import ballerina/http;
import ballerina/http.httpscerr;
import ballerina/log;

// The error shape that all ResolveX services use.
type ApiError record {|
    int status;
    string message;
    map<string> errors = {};
|};

# Gives every error the shared shape. The reason goes to the log only, never to the caller.
isolated service class ErrorInterceptor {
    *http:ResponseErrorInterceptor;

    isolated remote function interceptResponseError(error err) returns http:Response {
        if err is httpscerr:NotFoundError {
            return errorResponse(404, "Not found");
        }
        if err is httpscerr:MethodNotAllowedError {
            return errorResponse(405, "Method not allowed");
        }
        if err is httpscerr:UnsupportedMediaTypeError {
            return errorResponse(415, "Send the request as JSON");
        }
        if err is httpscerr:BadRequestError|http:PayloadBindingError|http:HeaderBindingError {
            return errorResponse(400, "The request is not valid");
        }
        log:printError("Unexpected error", err);
        return errorResponse(500, "Something went wrong. Please try again.");
    }
}

isolated function errorResponse(int status, string message) returns http:Response {
    ApiError body = {status, message};
    http:Response response = new;
    response.statusCode = status;
    response.setJsonPayload(body.toJson());
    return response;
}
