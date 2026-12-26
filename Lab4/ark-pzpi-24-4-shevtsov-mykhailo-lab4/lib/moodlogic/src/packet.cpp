#include "packet.h"

#include <stdio.h>
#include <string.h>

namespace mood {

// CRC-32 (IEEE), compatible with java.util.zip.CRC32. Start with crc = 0.
uint32_t crc32Update(uint32_t crc, const uint8_t* data, size_t n) {
    crc = ~crc;
    for (size_t i = 0; i < n; i++) {
        crc ^= data[i];
        for (int k = 0; k < 8; k++) crc = (crc >> 1) ^ (0xEDB88320u & (0u - (crc & 1u)));
    }
    return ~crc;
}

// The server builds the checked bytes in big-endian order.
static uint32_t crcBig(uint32_t crc, uint64_t value, int bytes) {
    uint8_t b[8];
    for (int i = 0; i < bytes; i++) b[i] = static_cast<uint8_t>(value >> (8 * (bytes - 1 - i)));
    return crc32Update(crc, b, bytes);
}

uint32_t packetCrc(const Packet& p) {
    uint32_t crc = 0;
    crc = crcBig(crc, p.seq, 4);
    crc = crcBig(crc, static_cast<uint64_t>(p.startTs), 8);
    for (int i = 0; i < SAMPLES_PER_PACKET; i++) {
        for (int j = 0; j < 3; j++) {
            uint32_t bits;
            memcpy(&bits, &p.accel[i][j], sizeof(bits));
            crc = crcBig(crc, bits, 4);
        }
    }
    crc = crc32Update(crc, p.contact, FLAGS_PER_PACKET);
    for (int i = 0; i < FLAGS_PER_PACKET; i++) crc = crcBig(crc, p.hr[i], 2);
    return crc;
}

std::string toJson(const Packet& p) {
    std::string s;
    s.reserve(11000);
    char buf[64];
    snprintf(buf, sizeof(buf), "{\"seq\":%lu,\"startTs\":%lld,\"accel\":[",
             static_cast<unsigned long>(p.seq), static_cast<long long>(p.startTs));
    s += buf;
    for (int i = 0; i < SAMPLES_PER_PACKET; i++) {
        // %.9g restores exactly the same float on the server, so the CRC matches
        snprintf(buf, sizeof(buf), "%s[%.9g,%.9g,%.9g]", i ? "," : "",
                 p.accel[i][0], p.accel[i][1], p.accel[i][2]);
        s += buf;
    }
    s += "],\"contact\":[";
    for (int i = 0; i < FLAGS_PER_PACKET; i++) {
        snprintf(buf, sizeof(buf), "%s%u", i ? "," : "", p.contact[i]);
        s += buf;
    }
    s += "],\"hr\":[";
    for (int i = 0; i < FLAGS_PER_PACKET; i++) {
        snprintf(buf, sizeof(buf), "%s%u", i ? "," : "", p.hr[i]);
        s += buf;
    }
    snprintf(buf, sizeof(buf), "],\"crc\":%lu}", static_cast<unsigned long>(packetCrc(p)));
    s += buf;
    return s;
}

}  // namespace mood
