    /**
     * Shakuhachi pitch database based on the pitch guide
     * Uses exact frequencies from the pitch guide for accuracy
     */
    object ShakuhachiPitchDatabase {

        /**
         * Pitch data from the pitch guide - exact frequencies for each length in Otsu register
         * This matches the "Enhanced Pitch Table" from the documentation
         */
        private val otsuPitchData = mapOf(
            ShakuhachiLength.L_1_3 to mapOf(
                ShakuhachiNote.RO to 392.0f,      // G4
                ShakuhachiNote.TSU to 415.0f,     // G#4
                ShakuhachiNote.RE to 440.0f,      // A4
                ShakuhachiNote.CHI to 466.0f,     // Bb4
                ShakuhachiNote.RI to 494.0f,      // B4
                ShakuhachiNote.RO_PRIME to 523.0f // C5
            ),
            ShakuhachiLength.L_1_4 to mapOf(
                ShakuhachiNote.RO to 370.0f,      // F#4
                ShakuhachiNote.TSU to 392.0f,     // G4
                ShakuhachiNote.RE to 415.0f,      // G#4
                ShakuhachiNote.CHI to 440.0f,     // A4
                ShakuhachiNote.RI to 466.0f,      // Bb4
                ShakuhachiNote.RO_PRIME to 494.0f // B4
            ),
            ShakuhachiLength.L_1_5 to mapOf(
                ShakuhachiNote.RO to 349.0f,      // F4
                ShakuhachiNote.TSU to 370.0f,     // F#4
                ShakuhachiNote.RE to 392.0f,      // G4
                ShakuhachiNote.CHI to 415.0f,     // G#4
                ShakuhachiNote.RI to 440.0f,      // A4
                ShakuhachiNote.RO_PRIME to 466.0f // Bb4
            ),
            ShakuhachiLength.L_1_6 to mapOf(
                ShakuhachiNote.RO to 330.0f,      // E4
                ShakuhachiNote.TSU to 349.0f,     // F4
                ShakuhachiNote.RE to 370.0f,      // F#4
                ShakuhachiNote.CHI to 392.0f,     // G4
                ShakuhachiNote.RI to 415.0f,      // G#4
                ShakuhachiNote.RO_PRIME to 440.0f // A4
            ),
            ShakuhachiLength.L_1_7 to mapOf(
                ShakuhachiNote.RO to 311.0f,      // Eb4
                ShakuhachiNote.TSU to 330.0f,     // E4
                ShakuhachiNote.RE to 349.0f,      // F4
                ShakuhachiNote.CHI to 370.0f,     // F#4
                ShakuhachiNote.RI to 392.0f,      // G4
                ShakuhachiNote.RO_PRIME to 415.0f // G#4
            ),
            ShakuhachiLength.L_1_8 to mapOf(
                ShakuhachiNote.RO to 294.0f,      // D4
                ShakuhachiNote.TSU to 311.0f,     // Eb4
                ShakuhachiNote.RE to 330.0f,      // E4
                ShakuhachiNote.CHI to 349.0f,     // F4
                ShakuhachiNote.RI to 370.0f,      // F#4
                ShakuhachiNote.RO_PRIME to 392.0f // G4
            ),
            ShakuhachiLength.L_1_9 to mapOf(
                ShakuhachiNote.RO to 277.0f,      // C#4
                ShakuhachiNote.TSU to 294.0f,     // D4
                ShakuhachiNote.RE to 311.0f,      // Eb4
                ShakuhachiNote.CHI to 330.0f,     // E4
                ShakuhachiNote.RI to 349.0f,      // F4
                ShakuhachiNote.RO_PRIME to 370.0f // F#4
            ),
            ShakuhachiLength.L_2_0 to mapOf(
                ShakuhachiNote.RO to 262.0f,      // C4
                ShakuhachiNote.TSU to 277.0f,     // C#4
                ShakuhachiNote.RE to 294.0f,      // D4
                ShakuhachiNote.CHI to 311.0f,     // Eb4
                ShakuhachiNote.RI to 330.0f,      // E4
                ShakuhachiNote.RO_PRIME to 349.0f // F4
            ),
            ShakuhachiLength.L_2_1 to mapOf(
                ShakuhachiNote.RO to 247.0f,      // B3
                ShakuhachiNote.TSU to 262.0f,     // C4
                ShakuhachiNote.RE to 277.0f,      // C#4
                ShakuhachiNote.CHI to 294.0f,     // D4
                ShakuhachiNote.RI to 311.0f,      // Eb4
                ShakuhachiNote.RO_PRIME to 330.0f // E4
            ),
            ShakuhachiLength.L_2_3 to mapOf(
                ShakuhachiNote.RO to 233.0f,      // Bb3
                ShakuhachiNote.TSU to 247.0f,     // B3
                ShakuhachiNote.RE to 262.0f,      // C4
                ShakuhachiNote.CHI to 277.0f,     // C#4
                ShakuhachiNote.RI to 294.0f,      // D4
                ShakuhachiNote.RO_PRIME to 311.0f // Eb4
            ),
            ShakuhachiLength.L_2_4 to mapOf(
                ShakuhachiNote.RO to 220.0f,      // A3
                ShakuhachiNote.TSU to 233.0f,     // Bb3
                ShakuhachiNote.RE to 247.0f,      // B3
                ShakuhachiNote.CHI to 262.0f,     // C4
                ShakuhachiNote.RI to 277.0f,      // C#4
                ShakuhachiNote.RO_PRIME to 294.0f // D4
            ),
            ShakuhachiLength.L_2_6 to mapOf(
                ShakuhachiNote.RO to 208.0f,      // G#3
                ShakuhachiNote.TSU to 220.0f,     // A3
                ShakuhachiNote.RE to 233.0f,      // Bb3
                ShakuhachiNote.CHI to 247.0f,     // B3
                ShakuhachiNote.RI to 262.0f,      // C4
                ShakuhachiNote.RO_PRIME to 277.0f // C#4
            ),
            ShakuhachiLength.L_2_8 to mapOf(
                ShakuhachiNote.RO to 196.0f,      // G3
                ShakuhachiNote.TSU to 208.0f,     // G#3
                ShakuhachiNote.RE to 220.0f,      // A3
                ShakuhachiNote.CHI to 233.0f,     // Bb3
                ShakuhachiNote.RI to 247.0f,      // B3
                ShakuhachiNote.RO_PRIME to 262.0f // C4
            )
        )

        fun getPitches(lengthShaku: Double, register: ShakuhachiRegister): List<ShakuhachiPitch> {
            // Find the closest standard length
            val length = ShakuhachiLength.entries.find { it.value == lengthShaku }
            if (length == null) {
                // If exact length not found, use the calculation method as fallback
                return getPitchesFallback(lengthShaku, register)
            }

            // Get the base frequencies from Otsu register
            val baseFreqs = otsuPitchData[length] ?: return emptyList()

            // Apply register shift
            val registerShift = when (register) {
                ShakuhachiRegister.OTSU -> 0
                ShakuhachiRegister.KAN -> 12      // One octave up
                ShakuhachiRegister.DAI_KAN -> 19 // Approx 1.5 octaves up
            }

            return baseFreqs.map { (note, freq) ->
                val shiftedFreq = freq * (2.0f.pow(registerShift / 12.0f))
                val westernNote = getWesternNoteName(shiftedFreq)
                val holeStates = getHoleStatesForNote(note)
                ShakuhachiPitch(note, shiftedFreq, westernNote, holeStates)
            }
        }

        /**
         * Fallback method using calculation for non-standard lengths
         */
        private fun getPitchesFallback(lengthShaku: Double, register: ShakuhachiRegister): List<ShakuhachiPitch> {
            val registerShifts = mapOf(
                ShakuhachiRegister.OTSU to 0,
                ShakuhachiRegister.KAN to 12,
                ShakuhachiRegister.DAI_KAN to 19,
            )
            val registerShift = registerShifts[register]!!

            // Reference: 1.8 shaku is D4 (294Hz from pitch guide)
            val refLength = 1.8
            val refFrequency = 294.0 // Frequency of D4 from pitch guide

            // Calculate frequency: f1 * L1 = f2 * L2
            val targetFrequency = (refFrequency * refLength) / lengthShaku

            // Convert frequency to MIDI note number
            // Formula: n = 12 * log2(f / 440) + 69
            val midiNote = (12 * log2(targetFrequency / 440.0) + 69).roundToInt()

            return listOf(
                makePitch(ShakuhachiNote.RO, midiNote, 0, registerShift),
                makePitch(ShakuhachiNote.TSU, midiNote, 2, registerShift),  // Minor third
                makePitch(ShakuhachiNote.RE, midiNote, 4, registerShift),  // Major third
                makePitch(ShakuhachiNote.CHI, midiNote, 5, registerShift),  // Fourth
                makePitch(ShakuhachiNote.RI, midiNote, 7, registerShift),  // Fifth
                makePitch(ShakuhachiNote.RO_PRIME, midiNote, 12, registerShift), // Octave
            )
        }
