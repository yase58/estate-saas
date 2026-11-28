package tr.com.yavuzduran.matching;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tr.com.yavuzduran.inquiry.Inquiry;
import tr.com.yavuzduran.inquiry.InquiryStatus;
import tr.com.yavuzduran.listing.Listing;
import tr.com.yavuzduran.listing.ListingStatus;

/**
 * Rule-based inquiry ↔ listing score (#11, no AI). Hard rules exclude a pair; otherwise the score adds up:
 * region 35, budget 30, area 15, rooms 15, mortgage 5. Every part leaves a reason the agent can read.
 */
final class MatchingEngine {

	/** Pairs scoring below this are not stored. */
	static final int THRESHOLD = 50;

	/** A price above the budget by more than this is no match. */
	static final double PRICE_OVER_LIMIT = 0.15;

	private static final Pattern ROOMS = Pattern.compile("^(\\d+)\\+");

	private MatchingEngine() {
	}

	record Result(int score, List<String> reasons) {
	}

	static Optional<Result> score(Inquiry i, Listing l) {
		if (i.getStatus() != InquiryStatus.OPEN || l.getStatus() != ListingStatus.ACTIVE
				|| i.getDealType() != l.getDealType() || i.getPropertyType() != l.getPropertyType()) {
			return Optional.empty();
		}
		if (i.getProvinceId() != null && l.getProvinceId() != null && !i.getProvinceId().equals(l.getProvinceId())) {
			return Optional.empty();
		}
		var reasons = new ArrayList<String>();
		Integer budget = budget(i, l, reasons);
		if (budget == null) {
			return Optional.empty();
		}
		int score = region(i, l, reasons) + budget + area(i, l, reasons) + rooms(i, l, reasons) + mortgage(i, l, reasons);
		return Optional.of(new Result(Math.min(100, score), List.copyOf(reasons)));
	}

	private static int region(Inquiry i, Listing l, List<String> reasons) {
		if (i.getProvinceId() == null) {
			reasons.add("Konum fark etmiyor");
			return 20;
		}
		if (l.getProvinceId() == null) {
			reasons.add("İlanın konumu belirtilmemiş");
			return 10;
		}
		boolean hasDistricts = !i.getDistrictIds().isEmpty();
		boolean inDistrict = l.getDistrictId() != null && i.getDistrictIds().contains(l.getDistrictId());
		if (!i.getNeighbourhoodIds().isEmpty() && l.getNeighbourhoodId() != null
				&& i.getNeighbourhoodIds().contains(l.getNeighbourhoodId())) {
			reasons.add("Aynı mahalle");
			return 35;
		}
		if (inDistrict) {
			if (i.getNeighbourhoodIds().isEmpty()) {
				reasons.add("Aynı ilçe");
				return 30;
			}
			reasons.add("Aynı ilçe, farklı mahalle");
			return 22;
		}
		if (hasDistricts) {
			reasons.add("Aynı il, farklı ilçe");
			return 8;
		}
		reasons.add("Aynı il");
		return 25;
	}

	/** null when the price is too far above the budget. */
	private static Integer budget(Inquiry i, Listing l, List<String> reasons) {
		BigDecimal price = l.getPrice();
		BigDecimal min = i.getBudgetMin();
		BigDecimal max = i.getBudgetMax();
		if (price == null || (min == null && max == null)) {
			reasons.add(price == null ? "Fiyat belirtilmemiş" : "Bütçe belirtilmemiş");
			return 15;
		}
		if (max != null && price.compareTo(max) > 0) {
			int pct = percent(price.subtract(max), max);
			if (pct > PRICE_OVER_LIMIT * 100) {
				return null;
			}
			reasons.add("Fiyat bütçenin %" + pct + " üstünde");
			return pct <= 10 ? 20 : 12;
		}
		if (min != null && price.compareTo(min) < 0) {
			int pct = percent(min.subtract(price), min);
			reasons.add("Fiyat bütçenin %" + pct + " altında");
			return pct <= 15 ? 25 : 15;
		}
		reasons.add("Fiyat bütçe içinde");
		return 30;
	}

	private static int area(Inquiry i, Listing l, List<String> reasons) {
		Integer area = l.getAreaNet() != null ? l.getAreaNet() : l.getAreaGross();
		if (area == null || (i.getAreaMin() == null && i.getAreaMax() == null)) {
			return 8;
		}
		int min = i.getAreaMin() == null ? 0 : i.getAreaMin();
		int max = i.getAreaMax() == null ? Integer.MAX_VALUE : i.getAreaMax();
		if (area >= min && area <= max) {
			reasons.add(area + " m², aranan aralıkta");
			return 15;
		}
		if (area >= min * 0.9 && area <= max * 1.1) {
			reasons.add(area + " m², aranana yakın");
			return 9;
		}
		reasons.add(area + " m², aranan aralığın dışında");
		return 0;
	}

	private static int rooms(Inquiry i, Listing l, List<String> reasons) {
		if (i.getRoomTypes().isEmpty() || l.getRoomType() == null) {
			return 10;
		}
		if (i.getRoomTypes().contains(l.getRoomType())) {
			reasons.add("Oda sayısı uygun (" + l.getRoomType() + ")");
			return 15;
		}
		Integer rooms = rooms(l.getRoomType());
		boolean near = rooms != null && i.getRoomTypes().stream()
			.map(MatchingEngine::rooms)
			.anyMatch(r -> r != null && Math.abs(r - rooms) == 1);
		reasons.add("Oda sayısı " + (near ? "yakın" : "farklı") + " (" + l.getRoomType() + ")");
		return near ? 7 : 0;
	}

	private static int mortgage(Inquiry i, Listing l, List<String> reasons) {
		if (!i.isMortgage()) {
			return 5;
		}
		if (l.isMortgageEligible()) {
			reasons.add("Krediye uygun");
			return 5;
		}
		reasons.add("Müşteri kredi kullanacak, ilan krediye uygun değil");
		return 0;
	}

	private static Integer rooms(String type) {
		Matcher m = ROOMS.matcher(type);
		return m.find() ? Integer.parseInt(m.group(1)) : null;
	}

	private static int percent(BigDecimal part, BigDecimal whole) {
		return part.multiply(BigDecimal.valueOf(100)).divide(whole, 0, RoundingMode.HALF_UP).intValue();
	}

}
