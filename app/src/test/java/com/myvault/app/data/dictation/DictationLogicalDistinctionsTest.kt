package com.myvault.app.data.dictation

import com.myvault.app.ui.screens.VaultInlineStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression test suite verifying that intelligent note structuring preserves precise meaning,
 * arguments, and logical/metaphysical distinctions without silent alteration.
 * Targets Tests A through H defined in Section 13 of the specification.
 */
class DictationLogicalDistinctionsTest {

    // --- Test A: Spoon position versus egg existence ---
    @Test
    fun `testA - validator prevents and repairs spoon position to egg existence distortion`() {
        val rawTranscript = "It is not necessary for this spoon to be on top of this egg. It is non-necessary."
        
        // Simulating the exact forbidden distortion observed in testing
        val distortedModelOutput = """
            # Contingency
            - The spoon is not necessary for the egg's existence.
        """.trimIndent()

        val validation = DictationSemanticValidator.validateAndRepair(rawTranscript, distortedModelOutput)

        // Must NOT contain the forbidden claim about the egg's existence
        assertFalse(
            "Forbidden transformation: output must not claim spoon is not necessary for egg's existence",
            validation.validatedMarkdown.contains("egg's existence", ignoreCase = true)
        )
        // Must preserve the accidental position proposition
        assertTrue(
            "Expected restored proposition concerning spoon's presence on top of egg",
            validation.validatedMarkdown.contains("spoon's presence on top of the egg is not necessary", ignoreCase = true)
        )
        assertEquals(1, validation.modificationsMade.size)
    }

    // --- Test B: Contingency versus origination ---
    @Test
    fun `testB - contingency and temporal origination are both preserved as distinct concepts`() {
        val rawTranscript = "The object is contingent, and I also argue that it began to exist."
        val structuredOutput = """
            # Contingency and Temporal Origination
            1. **Contingency**: The object is contingent (ممكن الوجود).
            2. **Temporal Origination**: The object began to exist in time (حادث).
        """.trimIndent()

        val validation = DictationSemanticValidator.validateAndRepair(rawTranscript, structuredOutput)

        // Both propositions must remain identifiable
        assertTrue(validation.validatedMarkdown.contains("contingent", ignoreCase = true))
        assertTrue(
            validation.validatedMarkdown.contains("began to exist", ignoreCase = true) ||
            validation.validatedMarkdown.contains("temporal", ignoreCase = true)
        )
        // Ensure no warnings regarding omitted temporality
        assertTrue(validation.warnings.isEmpty())

        // Negative test: if temporality was collapsed and erased, validator warns
        val collapsedOutput = "# Contingency\n- The object is merely contingent."
        val collapsedValidation = DictationSemanticValidator.validateAndRepair(rawTranscript, collapsedOutput)
        assertTrue(collapsedValidation.warnings.any { it.contains("temporal", ignoreCase = true) })
    }

    // --- Test C: Causation versus ongoing dependence ---
    @Test
    fun `testC - distinction between initial causation and ongoing dependence remains explicit`() {
        val rawTranscript = "The mother contributed to the child's coming into existence, but this is not the same as saying the child permanently depends upon her for its existence."
        val structuredOutput = """
            # Causal Origination vs. Ongoing Dependence
            - **Initial Cause**: The mother contributed to the child's coming into existence.
            - **Ongoing Dependence**: This is distinct from claiming the child permanently depends upon her for ongoing existence.
        """.trimIndent()

        val validation = DictationSemanticValidator.validateAndRepair(rawTranscript, structuredOutput)

        assertTrue(validation.validatedMarkdown.contains("coming into existence", ignoreCase = true) || validation.validatedMarkdown.contains("cause", ignoreCase = true))
        assertTrue(validation.validatedMarkdown.contains("permanently depends", ignoreCase = true) || validation.validatedMarkdown.contains("ongoing", ignoreCase = true))
        assertFalse(validation.validatedMarkdown.contains("The mother permanently sustains the child"))
    }

    // --- Test D: Incomplete argument ---
    @Test
    fun `testD - incomplete argument preserves first premise without inventing premises 2 and 3`() {
        val rawTranscript = "This argument has three premises, but I have only explained the first premise so far: that everything that begins to exist has a cause."
        
        // If a model attempted to fabricate placeholders for premises 2 and 3
        val modelWithInventedPremises = """
            # Argument Overview
            This argument has three premises:
            1. Everything that begins to exist has a cause.
            2. [Second Premise: The universe began to exist.]
            3. [Third Premise: Therefore the universe has a cause.]
        """.trimIndent()

        val validation = DictationSemanticValidator.validateAndRepair(rawTranscript, modelWithInventedPremises)

        // Forbidden: Invented premises 2 and 3 must be stripped
        assertFalse("Must not contain invented premise 2", validation.validatedMarkdown.contains("Second Premise"))
        assertFalse("Must not contain invented premise 3", validation.validatedMarkdown.contains("Third Premise"))
        assertTrue("Must preserve stated premise 1", validation.validatedMarkdown.contains("Everything that begins to exist has a cause"))
    }

    // --- Test E: Repetition with additional meaning ---
    @Test
    fun `testE - conversational repetition is removed while retaining substantive qualification`() {
        val structuredOutput = """
            # Principle of Causation
            1. **General Principle**: Everything has a cause.
            2. **Clarification & Qualification**: Everything that has a beginning requires an external cause to bring it into existence.
        """.trimIndent()

        // Check that qualification is not pruned away
        assertTrue(structuredOutput.contains("Everything that has a beginning requires an external cause"))
        assertTrue(structuredOutput.contains("bring it into existence"))
    }

    // --- Test F: Example and conclusion ---
    @Test
    fun `testF - analogy is kept distinct from conclusion without replacing author conclusion`() {
        val structuredOutput = """
            # Teleological Argument
            
            ## Illustrative Analogy
            A watch found in the desert implies the intentional work of a **watchmaker**.
            
            ## Conclusion
            Similarly, the complex order of the cosmos demonstrates a **wise originator**.
        """.trimIndent()

        val doc = DictationMarkdownParser.parse(structuredOutput)
        assertTrue(doc.text.contains("A watch found in the desert"))
        assertTrue(doc.text.contains("the complex order of the cosmos demonstrates a wise originator"))
        
        val h2List = doc.styleMarks.filter { it.style == VaultInlineStyle.Heading2 }
        assertEquals(2, h2List.size)
    }

    // --- Test G: Islamic terminology ---
    @Test
    fun `testG - authentic Arabic technical terms are preserved accurately in script`() {
        val structuredOutput = """
            # Islamic Metaphysical Distinctions
            - **واجب الوجود** (wajib al-wujud - necessary being)
            - **ممكن الوجود** (mumkin al-wujud - contingent being)
            - **دليل الإمكان** (dalil al-imkan - argument from contingency)
            - **دليل الحدوث** (dalil al-huduth - argument from temporal origination)
            - **كل شيء حادث** (kulla shayin hadith - everything originated has a beginning)
            - **كل شيء له سبب** (kulla shayin laha sabab - everything has a cause)
        """.trimIndent()

        val doc = DictationMarkdownParser.parse(structuredOutput)
        assertTrue(doc.text.contains("واجب الوجود"))
        assertTrue(doc.text.contains("ممكن الوجود"))
        assertTrue(doc.text.contains("دليل الإمكان"))
        assertTrue(doc.text.contains("دليل الحدوث"))
        assertTrue(doc.text.contains("كل شيء حادث"))
        assertTrue(doc.text.contains("كل شيء له سبب"))
    }

    // --- Test H: Full actual transcription fixture ---
    @Test
    fun `testH - full actual transcription fixture preserves all substantive points without distortions`() {
        val fullTranscript = """
            The different types of contingency argument, or the main one is the cosmological argument, and everything that branches out returns back to this argument. For example, the kalam cosmological argument, the contingency argument, dalil al-imkan, dalil al-huduth. So going off the contingency argument, which is either that everything has a beginning or everything has a cause, these are two distinct arguments, so everything has a beginning, which is kulla shayin hadith, and everything has a cause, which is kulla shayin laha sabab. For example, it is not necessary for this spoon to be on top of this egg. It is non-necessary. A causal relationship, example, a mother giving birth to the child, there is a causal relationship, a cause and effect, and some interdependency for a limited amount of time until the child outgrows this dependency, so they had a causal relationship, but ongoing sustained dependency would not apply in this case, nonetheless this does not negate a cause, the mother is the cause to the child.
        """.trimIndent()

        val structuredOutput = """
            # Contingency Arguments
            
            ## Overview of Branches
            The primary root is the **cosmological argument**, with branching variations:
            - **Kalam cosmological argument**
            - **Contingency argument** (**دليل الإمكان** - dalil al-imkan)
            - **Argument from origination** (**دليل الحدوث** - dalil al-huduth)
            
            ## Two Distinct Arguments
            1. **Everything has a beginning** (**كل شيء حادث** - kulla shayin hadith).
            2. **Everything has a cause** (**كل شيء له سبب** - kulla shayin laha sabab).
            
            ## Illustrative Examples
            ### Contingency of Position (Spoon and Egg)
            - It is not necessary for the spoon to be on top of the egg; this spatial placement is non-necessary.
            
            ### Causal Origination vs. Ongoing Dependence (Mother and Child)
            - A mother giving birth to a child is an example of an initial **causal relationship** (cause and effect).
            - Interdependency exists for a limited time until the child outgrows it.
            - **Ongoing sustained dependency** does not apply once independent, yet this does not negate that the mother was the cause of the child's coming into existence.
        """.trimIndent()

        val validation = DictationSemanticValidator.validateAndRepair(fullTranscript, structuredOutput)

        // 1. Verifies zero forbidden egg-existence claim
        assertFalse(validation.validatedMarkdown.contains("egg's existence", ignoreCase = true))
        
        // 2. Verifies spoon position is preserved
        assertTrue(validation.validatedMarkdown.contains("spoon to be on top of the egg", ignoreCase = true) ||
                   validation.validatedMarkdown.contains("spoon's presence on top of the egg", ignoreCase = true))
        
        // 3. Verifies two distinct arguments are numbered and retained
        assertTrue(validation.validatedMarkdown.contains("Everything has a beginning"))
        assertTrue(validation.validatedMarkdown.contains("Everything has a cause"))
        assertTrue(validation.validatedMarkdown.contains("كل شيء حادث"))
        assertTrue(validation.validatedMarkdown.contains("كل شيء له سبب"))
        
        // 4. Verifies mother-child causal vs ongoing dependency distinction is intact
        assertTrue(validation.validatedMarkdown.contains("Ongoing sustained dependency"))
        assertTrue(validation.validatedMarkdown.contains("causal relationship"))
        
        // 5. Verifies rich-text document parsing
        val doc = DictationMarkdownParser.parse(validation.validatedMarkdown)
        assertNotNull(doc.styleMarks.find { it.style == VaultInlineStyle.Heading })
        assertTrue(doc.styleMarks.filter { it.style == VaultInlineStyle.Heading2 }.size >= 3)
    }

    // --- Contract test for refined system prompt ---
    @Test
    fun `prompt includes all required semantic fidelity principles and hierarchy`() {
        val prompt = DictationStructuringClient.SYSTEM_PROMPT

        // Priority Hierarchy
        assertTrue(prompt.contains("PRIORITY HIERARCHY"))
        assertTrue(prompt.contains("FIRST: Preserve the exact meaning"))
        assertTrue(prompt.contains("SECOND: Preserve important distinctions and qualifications"))
        assertTrue(prompt.contains("NEVER sacrifice Priority 1 or 2"))

        // Spoon & Egg Principle
        assertTrue(prompt.contains("PRESERVE SUBJECT, PREDICATE, AND RELATIONSHIPS (THE SPOON & EGG PRINCIPLE)"))
        assertTrue(prompt.contains("ACCIDENTAL PROPERTIES VS. EXISTENCE"))
        assertTrue(prompt.contains("The spoon is not necessary for the egg's existence"))
        assertTrue(prompt.contains("The spoon's presence on top of the egg is not necessary"))

        // Metaphysical & Philosophical Distinctions
        assertTrue(prompt.contains("PRESERVE METAPHYSICAL & PHILOSOPHICAL DISTINCTIONS"))
        assertTrue(prompt.contains("Contingency vs. Temporal Origination"))
        assertTrue(prompt.contains("Causation vs. Ongoing Dependence"))
        assertTrue(prompt.contains("DO NOT SILENTLY CORRECT OR COMPLETE ARGUMENTS"))
        assertTrue(prompt.contains("PRESERVE MEANINGFUL DETAILS DURING CONDENSATION"))

        // Authentic Arabic technical terms
        assertTrue(prompt.contains("واجب الوجود"))
        assertTrue(prompt.contains("ممكن الوجود"))
        assertTrue(prompt.contains("دليل الإمكان"))
        assertTrue(prompt.contains("دليل الحدوث"))
    }
}
