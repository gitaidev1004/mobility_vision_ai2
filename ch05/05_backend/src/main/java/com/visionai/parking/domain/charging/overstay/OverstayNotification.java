package com.visionai.parking.domain.charging.overstay;

import com.visionai.parking.domain.charging.session.ChargeSession;
import jakarta.persistence.*;

import java.time.OffsetDateTime;

/**
 * 장기 점유 알림 한 건.
 *
 * <p>{@code (session_id, stage)} 에 유일 제약이 걸려 있다. 판정이 1분마다
 * 돌기 때문에, 막지 않으면 초과 상태가 유지되는 동안 분당 한 통씩 문자가
 * 나간다. 30분이면 서른 통이고, 그다음은 민원이다.</p>
 *
 * <p>단계를 셋으로 나눈 이유는 사람의 반응 시간 때문이다. 초과 직후의
 * 1차 알림은 "빼 주세요"이고, 한참 뒤의 최종 알림은 "과태료가 부과됩니다"
 * 다. 같은 문구를 세 번 보내는 것보다 단계마다 말이 달라야 움직인다.</p>
 */
@Entity
@Table(name = "overstay_notification",
       uniqueConstraints = @UniqueConstraint(name = "uk_noti_once",
               columnNames = {"session_id", "stage"}))
public class OverstayNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "judgement_id", nullable = false)
    private OverstayJudgement judgement;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private ChargeSession session;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Stage stage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Channel channel;

    @Column(nullable = false, length = 60)
    private String target;

    @Column(name = "sent_at", nullable = false)
    private OffsetDateTime sentAt;

    @Column(name = "acked_at")
    private OffsetDateTime ackedAt;

    @Column(name = "acked_by", length = 40)
    private String ackedBy;

    protected OverstayNotification() {
    }

    public OverstayNotification(OverstayJudgement judgement,
                                ChargeSession session, Stage stage,
                                Channel channel, String target,
                                OffsetDateTime sentAt) {
        this.judgement = judgement;
        this.session = session;
        this.stage = stage;
        this.channel = channel;
        this.target = target;
        this.sentAt = sentAt;
    }

    /** 관리자가 확인했다. 확인 시각은 발송보다 빠를 수 없다. */
    public void acknowledge(OffsetDateTime at, String admin) {
        this.ackedAt = at.isBefore(sentAt) ? sentAt : at;
        this.ackedBy = admin;
    }

    public boolean acknowledged() {
        return ackedAt != null;
    }

    public Long id() {
        return id;
    }

    public OverstayJudgement judgement() {
        return judgement;
    }

    public ChargeSession session() {
        return session;
    }

    public Stage stage() {
        return stage;
    }

    public Channel channel() {
        return channel;
    }

    public String target() {
        return target;
    }

    public OffsetDateTime sentAt() {
        return sentAt;
    }

    public OffsetDateTime ackedAt() {
        return ackedAt;
    }

    public String ackedBy() {
        return ackedBy;
    }

    /** 알림 단계. 초과 시간이 길어질수록 올라간다. */
    public enum Stage {
        FIRST("1차 안내", 0),
        SECOND("2차 경고", 15),
        FINAL("최종 통보", 30);

        private final String label;
        private final int afterOverMinutes;

        Stage(String label, int afterOverMinutes) {
            this.label = label;
            this.afterOverMinutes = afterOverMinutes;
        }

        public String label() {
            return label;
        }

        /** 초과 시간에 맞는 단계를 고른다. */
        public static Stage forOverMinutes(long overMinutes) {
            if (overMinutes >= FINAL.afterOverMinutes) {
                return FINAL;
            }
            if (overMinutes >= SECOND.afterOverMinutes) {
                return SECOND;
            }
            return FIRST;
        }
    }

    /** 발송 경로. */
    public enum Channel {
        SMS, PUSH, DASHBOARD
    }
}
