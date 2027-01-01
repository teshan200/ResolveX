# Where this service listens.
configurable int port = 8088;

# The key the other services send with an internal call. While it is empty, every internal call is refused.
configurable string internalApiKey = "";

# Where ticket-service runs. It is asked to escalate a ticket when a deadline has passed.
configurable string ticketServiceUrl = "http://localhost:8084";

# When an escalation is not possible yet, it is tried again after this time. The wait doubles every time, up to
# `LONGEST_RETRY_SECONDS`.
configurable decimal firstRetrySeconds = 60;
