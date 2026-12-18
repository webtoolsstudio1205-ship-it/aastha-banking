package com.aastha.banking.interest;

import java.time.Clock;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs the daily savings interest accrual at 00:05 UTC. */
@Component
@ConditionalOnProperty(name = "app.interest.accrual.enabled", havingValue = "true", matchIfMissing = true)
public class InterestAccrualScheduler {

	private static final Logger log = LoggerFactory.getLogger(InterestAccrualScheduler.class);

	private final InterestService interestService;

	private final Clock clock;

	public InterestAccrualScheduler(InterestService interestService, Clock clock) {
		this.interestService = interestService;
		this.clock = clock;
	}

	@Scheduled(cron = "${app.interest.accrual.cron:0 5 0 * * *}", zone = "UTC")
	public void runDailyAccrual() {
		LocalDate date = LocalDate.now(this.clock);
		try {
			AccrualRunResult result = this.interestService.runAccrual(date);
			if (result.accountsAccrued() > 0) {
				log.info("Interest accrual for {}: {} account(s), total {}", date, result.accountsAccrued(),
						result.totalAccrued());
			}
		}
		catch (RuntimeException ex) {
			log.error("Interest accrual for {} failed", date, ex);
		}
	}

}
