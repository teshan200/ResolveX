# Where this service listens.
configurable int port = 8088;

# The key the other services send with an internal call. While it is empty, every internal call is refused.
configurable string internalApiKey = "";
