package com.uth.smsguard.platform.sms

/** Reads the 8- or 16-bit concatenation information element from a 3GPP SMS-DELIVER PDU. */
internal object GsmConcatHeader {
    fun read(pdu: ByteArray): ConcatHeader? {
        fun octet(index: Int): Int {
            require(index in pdu.indices)
            return pdu[index].toInt() and 0xff
        }

        val deliver = 1 + octet(0) // SMSC address length
        val flags = octet(deliver)
        if ((flags and 0x03) != 0 || (flags and 0x40) == 0) return null

        // Originator length and type, address, PID, DCS, SCTS (7 octets), data length.
        val addressOctets = (octet(deliver + 1) + 1) / 2
        val userData = deliver + 13 + addressOctets
        val headerEnd = userData + 1 + octet(userData)
        require(headerEnd <= pdu.size)

        var offset = userData + 1
        var result: ConcatHeader? = null
        while (offset < headerEnd) {
            require(offset + 2 <= headerEnd)
            val identifier = octet(offset)
            val length = octet(offset + 1)
            val data = offset + 2
            require(data + length <= headerEnd)
            if (identifier == 0x00 || identifier == 0x08) {
                val bits = if (identifier == 0x00) 8 else 16
                val referenceOctets = bits / 8
                require(length == referenceOctets + 2 && result == null)
                val reference = if (bits == 8) octet(data)
                else (octet(data) shl 8) or octet(data + 1)
                val total = octet(data + referenceOctets)
                val sequence = octet(data + referenceOctets + 1)
                require(sequence in 1..total)
                result = ConcatHeader(reference, bits, total, sequence)
            }
            offset = data + length
        }
        return result
    }
}
