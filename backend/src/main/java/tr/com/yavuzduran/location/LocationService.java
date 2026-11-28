package tr.com.yavuzduran.location;

import java.text.Collator;
import java.util.Collection;
import java.util.Comparator;
import java.util.Locale;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.Ids;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.location.dto.LocationResponse;
import tr.com.yavuzduran.location.dto.NeighbourhoodResponse;
import tr.com.yavuzduran.tenant.TenantContext;

/**
 * The fixed location list (#9): provinces and districts are global reference data loaded once; neighbourhoods are
 * per office. Other features validate their location fields here so that matching compares the same ids.
 */
@Service
public class LocationService {

	private static Collator turkish() {
		return Collator.getInstance(Locale.forLanguageTag("tr")); // not thread-safe, so one per sort
	}

	private final JdbcTemplate jdbc;

	private final NeighbourhoodRepository neighbourhoods;

	private volatile List<LocationResponse> provinces;

	private volatile Map<Integer, District> districts;

	LocationService(JdbcTemplate jdbc, NeighbourhoodRepository neighbourhoods) {
		this.jdbc = jdbc;
		this.neighbourhoods = neighbourhoods;
	}

	record District(int id, int provinceId, String name) {
	}

	public List<LocationResponse> provinces() {
		if (provinces == null) {
			provinces = jdbc.query("select id, name from provinces", (rs, i) -> new LocationResponse(rs.getInt(1), rs.getString(2)))
				.stream()
				.sorted(Comparator.comparing(LocationResponse::name, turkish()))
				.toList();
		}
		return provinces;
	}

	public List<LocationResponse> districts(int provinceId) {
		return allDistricts().values()
			.stream()
			.filter(d -> d.provinceId() == provinceId)
			.sorted(Comparator.comparing(District::name, turkish()))
			.map(d -> new LocationResponse(d.id(), d.name()))
			.toList();
	}

	@Transactional(readOnly = true)
	public List<NeighbourhoodResponse> neighbourhoods(int districtId) {
		district(districtId);
		return neighbourhoods.findByDistrictIdOrderByName(districtId).stream().map(LocationService::response).toList();
	}

	/** Adds a neighbourhood to the office's list, or returns the existing one with that name. */
	@Transactional
	public NeighbourhoodResponse addNeighbourhood(int districtId, String rawName) {
		district(districtId);
		String name = rawName.trim().replaceAll("\\s+", " ");
		neighbourhoods.insertIfAbsent(Ids.newId(), TenantContext.require(), districtId, name);
		return neighbourhoods.findByName(districtId, name)
			.map(LocationService::response)
			.orElseThrow(() -> new IllegalStateException("neighbourhood not stored"));
	}

	/**
	 * Checks that the district lies in the province and the neighbourhoods in the district (any may be null/empty,
	 * but a district needs a province and a neighbourhood a single district).
	 */
	@Transactional(readOnly = true)
	public void validate(Integer provinceId, Collection<Integer> districtIds, Collection<UUID> neighbourhoodIds) {
		boolean hasDistricts = districtIds != null && !districtIds.isEmpty();
		boolean hasNeighbourhoods = neighbourhoodIds != null && !neighbourhoodIds.isEmpty();
		if (provinceId == null) {
			if (hasDistricts || hasNeighbourhoods) {
				throw new BadRequestException("Önce il seçin");
			}
			return;
		}
		if (provinces().stream().noneMatch(p -> p.id() == provinceId)) {
			throw new BadRequestException("Geçersiz il");
		}
		if (hasDistricts) {
			for (Integer id : districtIds) {
				var d = allDistricts().get(id);
				if (d == null || d.provinceId() != provinceId) {
					throw new BadRequestException("İlçe seçilen ile ait değil");
				}
			}
		}
		if (hasNeighbourhoods) {
			if (!hasDistricts) {
				throw new BadRequestException("Önce ilçe seçin");
			}
			var found = neighbourhoods.findByIdIn(neighbourhoodIds);
			if (found.size() != new java.util.HashSet<>(neighbourhoodIds).size()
					|| found.stream().anyMatch(n -> !districtIds.contains(n.getDistrictId()))) {
				throw new BadRequestException("Mahalle seçilen ilçelere ait değil");
			}
		}
	}

	public String provinceName(Integer id) {
		if (id == null) {
			return null;
		}
		return provinces().stream().filter(p -> p.id() == id).map(LocationResponse::name).findFirst().orElse(null);
	}

	public String districtName(Integer id) {
		var d = id == null ? null : allDistricts().get(id);
		return d == null ? null : d.name();
	}

	/** Names of the office's neighbourhoods by id. */
	@Transactional(readOnly = true)
	public Map<UUID, String> neighbourhoodNames(Collection<UUID> ids) {
		Map<UUID, String> names = new HashMap<>();
		if (ids != null && !ids.isEmpty()) {
			neighbourhoods.findByIdIn(ids).forEach(n -> names.put(n.getId(), n.getName()));
		}
		return names;
	}

	private District district(int id) {
		var d = allDistricts().get(id);
		if (d == null) {
			throw new NotFoundException("İlçe bulunamadı");
		}
		return d;
	}

	private Map<Integer, District> allDistricts() {
		if (districts == null) {
			Map<Integer, District> all = new HashMap<>();
			jdbc.query("select id, province_id, name from districts",
					(rs) -> {
						all.put(rs.getInt(1), new District(rs.getInt(1), rs.getInt(2), rs.getString(3)));
					});
			districts = Map.copyOf(all);
		}
		return districts;
	}

	private static NeighbourhoodResponse response(Neighbourhood n) {
		return new NeighbourhoodResponse(n.getId(), n.getDistrictId(), n.getName());
	}

}
