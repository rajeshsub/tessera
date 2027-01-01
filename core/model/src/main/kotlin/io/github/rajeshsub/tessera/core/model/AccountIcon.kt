package io.github.rajeshsub.tessera.core.model

/** What an account's tile shows. */
sealed interface AccountIcon {
    /** The brand's own mark when the service's name matches one, otherwise letters. */
    data object Automatic : AccountIcon

    /** Letters, even when a brand matches. */
    data object Letters : AccountIcon

    /** A brand that was chosen by hand, by its name in the icon set. */
    data class Brand(
        val name: String,
    ) : AccountIcon

    /** A small picture from the phone, as the bytes of an image file. */
    class Picture(
        val image: ByteArray,
    ) : AccountIcon {
        override fun equals(other: Any?) = other is Picture && image.contentEquals(other.image)

        override fun hashCode() = image.contentHashCode()

        override fun toString() = "Picture(${image.size} bytes)"
    }
}
