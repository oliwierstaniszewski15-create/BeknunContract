# BeknunContracts 1.0.0

Plugin for **Paper 1.21.11 / Java 21**. It adds player bounty contracts to Olicraft.

## Requirements

- Paper 1.21.11
- Java 21
- [Vault](https://www.spigotmc.org/resources/vault.34315/) and a Vault-compatible economy provider

Vault is a required runtime integration for creating, cancelling and paying contracts. If no economy provider is registered, the plugin still loads, but money transactions are unavailable and no contract is silently completed without payment.

## Commands

- `/contract create <player> <amount>` — place a bounty on an online player. The money is withdrawn immediately and held as the contract's reward.
- `/contract cancel <player>` — cancel your own active bounty or bounties on that player and receive a refund.
- `/contract list` — show active targets and their combined bounty values.
- `/contract top` — show hunters ranked by total money earned.
- `/contract help` — show command help.
- `/contract reload` — reload configuration (requires `beknuncontracts.admin`).

Aliases: `/contracts`, `/bounty`, `/bountyhunt`.

## Rules and safeguards

- You cannot place a bounty on yourself.
- A player cannot place more than one active bounty on the same target.
- A hunter cannot collect the reward from a bounty they personally issued.
- Only a player kill can complete a bounty; deaths without a player killer do not pay out.
- Bounties are paid only after Vault confirms the deposit succeeded.
- Multiple players may place bounties on the same target. A hunter can collect the other players' bounties from one qualifying kill, but never their own.
- Active contracts and the hunter leaderboard are saved in `plugins/BeknunContracts/data.yml` and survive restarts.

## Configuration

`config.yml` controls the minimum and maximum bounty, active-contract limits, leaderboard size and completion broadcasts.

## Build

Run from the project root:

```bash
mvn clean package
```

The output JAR is `target/BeknunContracts.jar`.

The included GitHub Actions workflow builds from the repository root and uploads the JAR as an artifact named `BeknunContracts-1.0.0`.
