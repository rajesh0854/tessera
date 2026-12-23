package tessera.core

import tessera.core.Access.*

/**
 * What an app is for, and the access that is ordinary for it.
 * This table is the only source of "unusual" warnings. It is meant to be read and corrected by hand.
 */
enum class Kind(private vararg val usual: Access, val alwaysLocation: Boolean = false, val sendsMuch: Boolean = false) {
    BACKUP(PHOTOS, CONTACTS, SMS, sendsMuch = true),
    BANKING(CAMERA, CONTACTS, SMS, LOCATION),
    BOOKS,
    CLEANER(PHOTOS),
    FITNESS(LOCATION, ACTIVITY, NEARBY, alwaysLocation = true),
    GAME(NEARBY),
    KEYBOARD(CONTACTS, MICROPHONE),
    MAPS(LOCATION, NEARBY, MICROPHONE, CAMERA, ACTIVITY, CONTACTS, alwaysLocation = true),
    MESSAGING(CONTACTS, MICROPHONE, CAMERA, PHOTOS, SMS, LOCATION, NEARBY, sendsMuch = true),
    MUSIC(NEARBY, MICROPHONE, PHOTOS),
    NEWS(LOCATION),
    NOTES(MICROPHONE, CAMERA, PHOTOS),
    PHOTO(CAMERA, PHOTOS, MICROPHONE, LOCATION, sendsMuch = true),
    RECIPES(CAMERA, PHOTOS),
    RECORDER(MICROPHONE, NEARBY, sendsMuch = true),
    RIDES(LOCATION, CONTACTS, CAMERA, MICROPHONE),
    SCANNER(CAMERA, PHOTOS),
    SHOPPING(CAMERA, LOCATION, PHOTOS),
    SMART_HOME(NEARBY, LOCATION, MICROPHONE, CAMERA, alwaysLocation = true, sendsMuch = true),
    SOCIAL(CAMERA, MICROPHONE, PHOTOS, CONTACTS, LOCATION, NEARBY, sendsMuch = true),
    TORCH(CAMERA),
    TRAVEL(LOCATION, CAMERA, NEARBY),
    VIDEO(CAMERA, MICROPHONE, PHOTOS, NEARBY, sendsMuch = true),
    WEATHER(LOCATION, alwaysLocation = true);

    fun expects(a: Access) = a in usual

    companion object {
        /**
         * From ApplicationInfo.category. "Productivity" and "Accessibility" cover too many kinds of app
         * to judge, so they give null and the person is asked instead.
         */
        fun fromCategory(category: Int): Kind? = when (category) {
            0 -> GAME; 1 -> MUSIC; 2 -> VIDEO; 3 -> PHOTO; 4 -> SOCIAL; 5 -> NEWS; 6 -> MAPS
            else -> null
        }

        /**
         * Android's categories are wide: "social" also holds messengers, and "maps" holds taxis and running apps. So a
         * category alone only makes access unusual when none of the kinds it may stand for would need it.
         */
        fun within(category: Int): Set<Kind> = when (category) {
            0 -> setOf(GAME); 1 -> setOf(MUSIC, RECORDER, VIDEO); 2 -> setOf(VIDEO, SOCIAL); 3 -> setOf(PHOTO, SCANNER, SOCIAL); 4 -> setOf(SOCIAL, MESSAGING)
            5 -> setOf(NEWS, SOCIAL, VIDEO); 6 -> setOf(MAPS, RIDES, TRAVEL, FITNESS, SHOPPING)
            else -> emptySet()
        }
    }
}
