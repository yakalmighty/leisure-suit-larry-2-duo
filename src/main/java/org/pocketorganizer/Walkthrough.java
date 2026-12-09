package org.pocketorganizer;

import java.util.Arrays;
import java.util.List;

final class Walkthrough {
    static final String[] ITEMS = {
        "Dollar Bill", "Lottery Ticket", "Cruise Ticket", "Million Dollar Bill",
        "Swimsuit", "Wad O' Dough", "Passport", "Grotesque Gulp", "Sunscreen",
        "Onklunk", "Fruit", "Sewing Kit", "Spinach Dip", "Wig", "Bikini Top",
        "Bikini Bottom", "Knife", "Soap", "Matches", "Flower", "Hair Rejuvenator",
        "Suitcase", "Airline Ticket", "Parachute", "Bobby Pin", "Pamphlet",
        "Airsick Bag", "Stout Stick", "Vine", "Ashes", "Sand"
    };

    record Action(String command, List<Integer> rooms) {
        boolean appliesIn(int room) { return rooms.contains(room); }
    }

    record Step(String hint, List<Action> actions) {
        Step(String hint, Action... actions) { this(hint, Arrays.asList(actions)); }
    }

    private record Pickup(int item, Step step) {
        Pickup(int item, String hint, Action... actions) {
            this(item, new Step(hint, actions));
        }
    }

    private static Action action(String command, Integer... rooms) {
        return new Action(command, Arrays.asList(rooms));
    }

    private static final Pickup[] CITY = {
        new Pickup(1, "Walk into Eve's garage until Larry disappears behind the wall. Type GET DOLLAR.",
            action("GET DOLLAR", 23, 99)),
        new Pickup(2, "Go east to the Quikie Mart. At the counter, buy a lottery ticket and choose six numbers.",
            action("BUY TICKET", 114)),
        new Pickup(3, "Sit in the TV studio green room and follow the man to the dating show. Answer Barbara to win the cruise ticket.",
            action("SIT", 102)),
        new Pickup(4, "Return to the green room and wait for the woman. Follow her to the lottery show and enter the six numbers the receptionist gave you.",
            action("SIT", 102)),
        new Pickup(5, "Find the swimsuit at the back of Molto Lira. Pay with your lottery money.",
            action("GET SWIMSUIT", 116), action("BUY SWIMSUIT", 116)),
        new Pickup(7, "Return to Eve's house and search the garbage for your passport.",
            action("GET PASSPORT", 23, 99)),
        new Pickup(9, "Get a haircut at the barber shop. Then visit the drugstore and buy sunscreen.",
            action("SIT", 125), action("GET SUNSCREEN", 118), action("BUY SUNSCREEN", 118)),
        new Pickup(8, "Return to the Quikie Mart. Fill the large cup at the drink machine and pay the clerk.",
            action("FILL CUP", 114), action("PAY WOMAN", 114)),
        new Pickup(10, "Visit the music shop and talk to the woman to get the onklunk.",
            action("TALK WOMAN", 115))
    };
    private static final Pickup[] SHIP = {
        new Pickup(12, "Find the cabin next door to Larry's, open the drawer and take the sewing kit.",
            action("OPEN DRAWER", 33), action("GET KIT", 33)),
        new Pickup(11, "Go to Larry's cabin and take the fruit.",
            action("GET FRUIT", 32)),
        new Pickup(15, "Change into the swimsuit behind the closet. Apply sunscreen before swimming, dive for the bikini top and apply sunscreen again after getting out.",
            action("WEAR SWIMSUIT", 32), action("USE SUNSCREEN", 34), action("SWIM", 34), action("DIVE", 34), action("GET BIKINI", 134), action("CLIMB OUT", 34)),
        new Pickup(13, "Go to the ship's restaurant and take the spinach dip from the counter.",
            action("GET DIP", 35)),
        new Pickup(14, "Sit in the ship's barber chair to get the wig.",
            action("SIT", 37))
    };
    private static final Pickup[] RESORT = {
        new Pickup(20, "Take the flower on the jungle path before entering the resort.",
            action("GET FLOWER", 40)),
        new Pickup(17, "Speak to the man at the resort restaurant, sit down and take a knife.",
            action("TALK MAN", 43), action("SIT", 43), action("GET KNIFE", 43)),
        new Pickup(18, "Go to the resort guest room and take the soap.",
            action("GET SOAP", 44)),
        new Pickup(19, "Take the matches from the resort guest room.",
            action("GET MATCHES", 44)),
        new Pickup(16, "Get a haircut at the resort barber shop, then take the bikini bottom from the beach.",
            action("SIT", 45), action("GET BIKINI", 41))
    };
    private static final Pickup[] AIRPORT = {
        new Pickup(21, "Give the flower to the agents outside the airport. Go to the airport barber and sit for the hair treatment.",
            action("GIVE FLOWER", 50), action("SIT", 151)),
        new Pickup(22, "Show your passport where requested and wait for the green suitcase. Take it when it appears.",
            action("SHOW PASSPORT", 52, 53), action("GET LUGGAGE", 54)),
        new Pickup(23, "Buy an airline ticket at the ticket counter.",
            action("BUY TICKET", 52)),
        new Pickup(25, "Buy food in the airport snack bar and take the bobby pin.",
            action("BUY FOOD", 55), action("GET PIN", 55)),
        new Pickup(24, "Buy a parachute before continuing to the waiting area.",
            action("BUY PARACHUTE", 55)),
        new Pickup(26, "Take the pamphlet from the desk in the waiting area.",
            action("GET PAMPHLET", 57))
    };

    static Step next(int room, long inventory) {
        if (room < 0) return new Step("Start the game to get your next step.");
        int acquired = (int)(inventory >>> 32);
        return switch (room) {
            case 28, 31, 32, 33, 34, 35, 36, 37, 38, 131, 134, 138 ->
                nextPickup(acquired, SHIP, new Step("Move the switch on the bridge, then get into the lifeboat. Put on the wig and throw away the spinach dip.",
                    action("MOVE SWITCH", 36), action("JUMP IN LIFEBOAT", 38), action("USE WIG", 131), action("THROW DIP", 131)));
            case 40, 41, 42, 43, 44, 45, 47, 48, 400, 401 ->
                nextPickup(acquired, RESORT, new Step("Change into both bikini pieces in the guest room and put the soap into the top. Visit the barber again, pass the agents in disguise, and change back into your suit at the end of the cliff path.",
                    action("WEAR BIKINI", 44), action("PUT SOAP IN BIKINI", 44), action("SIT", 45), action("WEAR SUIT", 48)));
            case 50, 51, 52, 53, 54, 55, 56, 57, 58, 151 ->
                nextPickup(acquired, AIRPORT, new Step("Show the flight attendant your airline ticket, then take the jetway onto the plane.",
                    action("SHOW TICKET", 57)));
            case 61, 62, 63 ->
                nextPickup(acquired, new Pickup[]{new Pickup(27, "Get an airsick bag on the plane.",
            action("GET BAG", 61, 62))},
                    new Step("Give Ken the pamphlet to stop the drinks. At the emergency exit, use the pin, move the handle, put on your parachute and open the door.",
                    action("GIVE PAMPHLET TO KEN", 62), action("STAND", 62), action("USE PIN ON DOOR", 63), action("MOVE HANDLE", 63), action("WEAR PARACHUTE", 63), action("OPEN DOOR", 63)));
            case 64, 65 -> new Step("Pull the parachute cord while Larry is falling.",
                    action("USE PARACHUTE", 64, 65));
            case 70 -> new Step("Use your knife to cut the parachute rope holding Larry in the tree.",
                    action("USE KNIFE ON ROPE", 70));
            case 71, 72, 73, 700 -> nextPickup(acquired,
                new Pickup[]{new Pickup(28, "Take the stout stick beneath the tree.",
            action("GET STICK", 71))},
                new Step("Crawl under the bush to avoid the bees. Use the stick as the snake is about to strike, then follow the light path the monkey took.",
                    action("CRAWL", 71), action("USE STICK", 72)));
            case 74, 75, 76, 77, 78, 79, 80, 81, 181 ->
                nextPickup(acquired, new Pickup[]{
                    new Pickup(29, "Swing from vine to vine without touching the water, then take the loose vine.",
            action("REACH VINE", 74), action("SWING ON VINE", 74), action("GET VINE", 74)),
                    new Pickup(31, "Take sand from the beach.",
            action("GET SAND", 75)),
                    new Pickup(30, "Take ashes from the fire ring in the village.",
            action("GET ASHES", 77))
                }, new Step("Use the vine on the branch to cross the chasm. Use the ashes on the glacier and climb the stairs to the summit.",
                    action("USE VINE ON BRANCH", 79), action("USE ASHES ON ICE", 81, 181)));
            case 82, 83 -> new Step("At the summit, put the bag in the bottle, use the matches on the bag and drop the bottle into the crevice. Enter the elevator once the door opens.",
                    action("PUT BAG IN BOTTLE", 82), action("USE MATCHES ON BAG", 82), action("DROP BOTTLE IN CREVICE", 82));
            case 84, 85, 86, 178 -> new Step("Let the ending play out and follow the game's prompts.");
            case 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27,
                 99, 101, 102, 103, 104, 114, 115, 116, 118, 125 -> {
                if ((inventory & (1L << 1)) != 0 && (acquired & (1 << 2)) == 0)
                    yield new Step("Give your lottery ticket to the TV studio receptionist and write down the six numbers she tells you.",
                    action("GIVE TICKET", 101));
                yield nextPickup(acquired, CITY, new Step("Show your cruise ticket to the purser at the harbor and walk up the gangplank.",
                    action("SHOW TICKET", 26)));
            }
            default -> new Step("Follow the game's prompt to continue.");
        };
    }

    private static Step nextPickup(int acquired, Pickup[] route, Step exit) {
        for (Pickup step : route)
            if ((acquired & (1 << (step.item() - 1))) == 0) return step.step();
        return exit;
    }
}
