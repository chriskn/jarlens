package com.github.chriskn.jarlens.model.code

/** A field, [owner] being the class that declares it. */
data class FieldRef(val owner: String, val name: String)
