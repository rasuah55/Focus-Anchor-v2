package dev.oneapp.app.phone

import androidx.core.content.FileProvider

/** Hands one photo of a note to the app I share it with. It reaches photos/ and nothing else; a class of its own, beside the camera's provider. */
class NotePhotos : FileProvider()
