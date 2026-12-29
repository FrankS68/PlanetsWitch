package de.witchcafe.account;

import java.util.Optional;

import org.springframework.stereotype.Service;

import de.witchcafe.planets.RecentGamesService;

/** Answers which player a login is: by its planets.nu account, or by the account linked with it. */
@Service
public class OwnPlayerService {

    private final PlayerLinkService links;
    private final RecentGamesService recentGames;

    OwnPlayerService(PlayerLinkService links, RecentGamesService recentGames) {
        this.links = links;
        this.recentGames = recentGames;
    }

    /** the player's name as planets.nu spells it, empty when unknown */
    public Optional<String> nameOf(String userId) {
        if (!PlayerLinkService.canLink(userId)) {
            return recentGames.exactName(userId.substring(PlayerLinkService.PLANETS_USER.length()));
        }
        // the graph follows renamed accounts, the link keeps the old name
        return links.find(userId).map(link -> recentGames.nameOfAccount(link.getAccountId()).orElse(link.getPlayerName()));
    }
}
