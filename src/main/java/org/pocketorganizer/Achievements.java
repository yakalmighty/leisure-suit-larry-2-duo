package org.pocketorganizer;

final class Achievements {
    interface Condition { boolean met(int room, long inventory, int flags); }
    record Badge(String id, String title, String description, Condition condition) {}

    private static Badge item(int item, String title, String description) {
        return new Badge("item_" + item, title, description,
            (room, inventory, flags) -> (inventory & (1L << (31 + item))) != 0);
    }

    private static Badge award(int bit, String title, String description) {
        return new Badge("flag_" + bit, title, description,
            (room, inventory, flags) -> (flags & (1 << bit)) != 0);
    }

    private static Badge handedIn(int item, String title, String description) {
        return new Badge("used_" + item, title, description, (room, inventory, flags) ->
            (inventory & (1L << (31 + item))) != 0 && (inventory & (1L << (item - 1))) == 0);
    }

    private static Badge arrive(String id, String title, String description, int... rooms) {
        return new Badge(id, title, description, (room, inventory, flags) -> {
            for (int destination : rooms) if (destination == room) return true;
            return false;
        });
    }

    static final Badge LOWE_JOKE = new Badge("lowe_joke", "You've Found His Tickle Spot",
        "Get a bonus joke from A.I Lowe.", (room, inventory, flags) -> false);

    static final Badge[] ALL = {
        item(1, "A Dollar and a Dream", "Find the dollar in Eve's garage."),
        item(2, "Lucky Numbers", "Buy a lottery ticket at the Quikie Mart."),
        handedIn(2, "Write Those Down", "Hand in the lottery ticket at the TV studio."),
        item(3, "The Dating Connection", "Win the cruise ticket."),
        item(4, "Instant Millionaire", "Win the television lottery."),
        item(5, "Beachwear Budget", "Get the swimsuit at Molto Lira."),
        item(7, "Passport to Trouble", "Recover your passport at Eve's house."),
        item(9, "Sun Smart", "Get sunscreen at the drugstore."),
        item(8, "Big Gulp", "Get the Grotesque Gulp."),
        item(10, "An Onklunk of Your Own", "Get an onklunk from the music shop."),
        arrive("cruise", "All Aboard", "Board the Love Tub.", 28, 31, 32, 33, 34, 35, 36, 37, 38, 134),
        item(11, "Room Service", "Take the fruit from Larry's cabin."),
        item(12, "Needle and Thread", "Find the sewing kit next door."),
        item(15, "Deep Dive", "Retrieve the bikini top from the bottom of the pool."),
        item(13, "Dip to Go", "Collect the spinach dip."),
        item(14, "Hair Today", "Get a wig on the cruise ship."),
        award(10, "Beat the Timer", "Move the lifeboat timer switch on the bridge."),
        arrive("lifeboat", "Abandon Ship", "Make it into the lifeboat.", 131, 138),
        arrive("resort", "Land at Last", "Reach the resort island.", 40, 41, 42, 43, 44, 45, 47, 48),
        item(20, "Island Bouquet", "Collect the flower in the resort jungle."),
        item(17, "Cheese Knife", "Find a knife at the resort restaurant."),
        item(18, "Suds", "Take the soap from the guest room."),
        item(19, "Strike a Match", "Take the matches from the guest room."),
        item(16, "The Other Half", "Find the bikini bottom on the beach."),
        arrive("airport", "Made It Past the Agents", "Reach the airport after the resort disguise.",
            50, 51, 52, 53, 54, 55, 56, 57, 58, 151),
        item(21, "A Little Off the Top", "Get the hair rejuvenator at the airport."),
        item(22, "Baggage Claim", "Collect the green suitcase."),
        item(23, "One Way Out", "Buy an airline ticket."),
        item(25, "Pocket Locksmith", "Collect the bobby pin."),
        item(24, "Carry-On Insurance", "Buy a parachute."),
        item(26, "Required Reading", "Pick up the pamphlet."),
        arrive("flight", "Wheels Up", "Board the flight.", 61, 62, 63),
        item(27, "In Case of Turbulence", "Pick up an airsick bag."),
        handedIn(26, "Distracted by Reading", "Give Ken the pamphlet to stop the drink service."),
        arrive("jump", "Emergency Exit", "Get out of the plane.", 64, 65, 70),
        arrive("landing", "Any Landing You Walk Away From", "Survive the parachute landing.", 70, 71, 72, 73),
        item(28, "Stick With It", "Take the stout stick."),
        arrive("snake", "Snake Charmer", "Get past the snake and reach the quicksand.", 73, 74),
        arrive("quicksand", "Light on Your Feet", "Cross the quicksand and reach the jungle river.", 74),
        item(29, "Swing Shift", "Collect a vine after crossing the river."),
        item(31, "Pocket Beach", "Collect sand."),
        item(30, "Ashes to Ashes", "Collect ashes at the fire ring."),
        arrive("chasm", "Across the Chasm", "Reach the volcano path beyond the chasm.", 80, 81, 82, 181),
        arrive("summit", "On Top of Nontoonyt", "Reach the volcano summit.", 82, 83, 84),
        arrive("elevator", "Going Down", "Open the volcano elevator and get inside.", 83, 84),
        arrive("ending", "Looking for Love", "Reach the ending.", 85, 86),
        award(0, "A Peek Over the Fence", "Discover the Police Quest cameo through the liquor-store knothole."),
        award(3, "Green Room Bonus", "Find the optional green-room point."),
        award(4, "Dinner Theater", "Find the optional resort restaurant point."),
        award(5, "Fitness Inspiration", "Look at the jogger while he's out on the street."),
        award(8, "Reapply as Directed", "Put sunscreen back on after swimming."),
        award(9, "An Extra Precaution", "Earn the optional parachute point in the rear cabin."),
        LOWE_JOKE
    };
}
