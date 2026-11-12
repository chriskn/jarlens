package com.jarlens.model

/** What a method does, decided from its bytecode shape. */
enum class MethodKind {
    CONSTRUCTOR,
    GETTER,
    SETTER,
    FACTORY,
    DELEGATE,
    OTHER
}
