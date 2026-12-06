package com.realnike.order.service;

import com.realnike.order.enums.PaymentStatus;
import com.realnike.order.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name="payos.polling.enabled", havingValue="true", matchIfMissing=true)
public class PayOSPollingJob {
    private final PaymentRepository payments;
    private final PayOSService payOS;
    private long cursor = 0;
    private final com.realnike.order.repository.PayOSDraftRepository drafts;
    private final PayOSDraftService draftService;
    private long draftCursor=0;
    @Scheduled(initialDelayString="${payos.polling.initial-delay-ms:10000}", fixedDelayString="${payos.polling.delay-ms:5000}")
    public void pollDrafts(){
        var ids=drafts.pending(draftCursor,PageRequest.of(0,10));
        for(Long id:ids){try{draftService.sync(id);}catch(RuntimeException e){log.warn("PayOS draft {} chưa đối soát được ({})",id,e.getClass().getSimpleName());}draftCursor=id;}
        if(ids.size()<10)draftCursor=0;
    }


    @Scheduled(initialDelayString="${payos.polling.initial-delay-ms:10000}", fixedDelayString="${payos.polling.delay-ms:5000}")
    public void poll() {
        var ids = payments.pendingPayOSIds(PaymentStatus.UNPAID, cursor, PageRequest.of(0, 10));
        if (ids.isEmpty()) { cursor = 0; return; }
        for (Long id : ids) {
            try { payOS.syncPaymentStatus(id); }
            catch (RuntimeException e) { log.warn("PayOS: chưa đối soát được đơn {} ({})", id, e.getClass().getSimpleName()); }
            cursor = id;
        }
        if (ids.size() < 10) cursor = 0;
    }
}
