package moodtrace.ingest;

import lombok.RequiredArgsConstructor;
import moodtrace.common.ApiException;
import moodtrace.consent.ConsentService;
import moodtrace.consent.ConsentType;
import moodtrace.device.SessionStatus;
import moodtrace.device.WearSession;
import moodtrace.device.WearSessionRepository;
import moodtrace.ingest.IngestDtos.PacketRequest;
import moodtrace.ingest.IngestDtos.PacketResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PacketIngestService {

    private final WearSessionRepository sessions;
    private final SensorPacketRepository packets;
    private final ConsentService consents;

    @Transactional
    public PacketResponse ingest(UUID userId, UUID sessionId, PacketRequest req) {
        consents.require(userId, ConsentType.MOTION);

        WearSession session = sessions.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Session not found"));
        if (session.getStatus() != SessionStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "Session is not active");
        }

        byte[] accel = PacketCodec.encodeAccel(req.accel());
        byte[] contact = PacketCodec.encodeContact(req.contact());
        byte[] hr = PacketCodec.encodeHr(req.hr());

        long expected = PacketCodec.crc32(req.seq(), req.startTs(), accel, contact, hr);
        if (expected != req.crc()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Checksum mismatch");
        }

        if (packets.existsByIdSessionIdAndIdSeq(sessionId, req.seq())) {
            return new PacketResponse("DUPLICATE", req.seq());
        }

        // без згоди на пульс значення пульсу не зберігаються
        if (!consents.isGranted(userId, ConsentType.PULSE)) {
            hr = new byte[hr.length];
        }

        SensorPacket packet = new SensorPacket();
        packet.setId(new SensorPacketId(sessionId, req.seq(), Instant.ofEpochMilli(req.startTs())));
        packet.setSession(session);
        packet.setAccel(accel);
        packet.setContact(contact);
        packet.setHr(hr);
        packet.setCrc(req.crc());
        packets.save(packet);

        return new PacketResponse("ACCEPTED", req.seq());
    }
}