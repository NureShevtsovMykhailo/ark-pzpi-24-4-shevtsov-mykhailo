// Sensor packet in the format of the server (PacketCodec.java).
#pragma once
#include <string>

#include "signal_logic.h"

namespace mood {

struct Packet {
    uint32_t seq;
    int64_t startTs;  // Unix time, ms
    float accel[SAMPLES_PER_PACKET][3];
    uint8_t contact[FLAGS_PER_PACKET];
    uint16_t hr[FLAGS_PER_PACKET];
};

uint32_t crc32Update(uint32_t crc, const uint8_t* data, size_t n);
uint32_t packetCrc(const Packet& p);
std::string toJson(const Packet& p);

}  // namespace mood
