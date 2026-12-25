package moodtrace.ingest;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import moodtrace.device.WearSession;

@Entity
@Table(name = "sensor_packets")
@Getter @Setter @NoArgsConstructor
public class SensorPacket {

    @EmbeddedId
    private SensorPacketId id;

    @MapsId("sessionId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id")
    private WearSession session;

    @Column(nullable = false)
    private byte[] accel;

    @Column(nullable = false)
    private byte[] contact;

    @Column(nullable = false)
    private byte[] hr;

    @Column(nullable = false)
    private long crc;

    /** Чи враховано пакет у хвилинних вікнах (V3__processing.sql). */
    @Column(nullable = false)
    private boolean processed;
}