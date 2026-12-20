package pl.beknun.contracts;

import java.util.UUID;

public record BountyContract(
        UUID id,
        UUID targetId,
        String targetName,
        UUID issuerId,
        String issuerName,
        double amount,
        long createdAt
) {
}
