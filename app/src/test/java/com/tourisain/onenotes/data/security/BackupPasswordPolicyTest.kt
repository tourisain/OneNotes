package com.tourisain.onenotes.data.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupPasswordPolicyTest {
    @Test
    fun acceptsPasswordWithAllFourCharacterClassesAtMinimumLength() {
        assertTrue(BackupPasswordPolicy.isStrong("Abcdefgh1!"))
    }

    @Test
    fun rejectsPasswordShorterThanMinimum() {
        assertFalse(BackupPasswordPolicy.isStrong("Abcde1!"))
    }

    @Test
    fun rejectsPasswordMissingLowercase() {
        assertFalse(BackupPasswordPolicy.isStrong("ABCDEFGH1!"))
    }

    @Test
    fun rejectsPasswordMissingUppercase() {
        assertFalse(BackupPasswordPolicy.isStrong("abcdefgh1!"))
    }

    @Test
    fun rejectsPasswordMissingDigit() {
        assertFalse(BackupPasswordPolicy.isStrong("Abcdefgh!!"))
    }

    @Test
    fun rejectsPasswordMissingSymbol() {
        assertFalse(BackupPasswordPolicy.isStrong("Abcdefgh12"))
    }

    @Test
    fun rejectsBlankAndEmptyPasswords() {
        assertFalse(BackupPasswordPolicy.isStrong(""))
        assertFalse(BackupPasswordPolicy.isStrong("          "))
    }

    @Test
    fun minimumLengthIsTen() {
        assertFalse(BackupPasswordPolicy.isStrong("Abcdef1!xy".dropLast(1)))
        assertTrue(BackupPasswordPolicy.isStrong("Abcdef1!xy"))
    }

    @Test
    fun rejectsPasswordsInTheLegacySixToNineCharacterRange() {
        assertFalse(BackupPasswordPolicy.isStrong("Ab1!"))
        assertFalse(BackupPasswordPolicy.isStrong("Abcdef1!x"))
        assertFalse(BackupPasswordPolicy.isStrong("Abcdefg1!"))
    }
}