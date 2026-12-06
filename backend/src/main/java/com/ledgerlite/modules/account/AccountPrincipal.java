package com.ledgerlite.modules.account;

import java.util.UUID;

public record AccountPrincipal(long accountId, String accountName, UUID sessionId) {
}
