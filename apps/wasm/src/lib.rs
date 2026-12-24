use wasm_bindgen::prelude::*;

const EARTH_RADIUS_M: f64 = 6_371_008.8;

fn point_segment_distance_m(
    lat: f64,
    lon: f64,
    start_lat: f64,
    start_lon: f64,
    end_lat: f64,
    end_lon: f64,
) -> f64 {
    let scale_x = start_lat.to_radians().cos() * EARTH_RADIUS_M;
    let start_x = 0.0;
    let start_y = 0.0;
    let end_x = (end_lon - start_lon).to_radians() * scale_x;
    let end_y = (end_lat - start_lat).to_radians() * EARTH_RADIUS_M;
    let point_x = (lon - start_lon).to_radians() * scale_x;
    let point_y = (lat - start_lat).to_radians() * EARTH_RADIUS_M;
    let dx = end_x - start_x;
    let dy = end_y - start_y;
    let length_squared = dx * dx + dy * dy;
    let fraction = if length_squared == 0.0 {
        0.0
    } else {
        (((point_x - start_x) * dx + (point_y - start_y) * dy) / length_squared)
            .clamp(0.0, 1.0)
    };
    let offset_x = point_x - (start_x + fraction * dx);
    let offset_y = point_y - (start_y + fraction * dy);
    (offset_x * offset_x + offset_y * offset_y).sqrt()
}

fn pair_count(points: &[f64]) -> usize {
    points.len() / 2
}

#[wasm_bindgen]
pub fn simplify_route(points: &[f64], tolerance_m: f64) -> Vec<f64> {
    let count = pair_count(points);
    if count <= 2 {
        return points[..count * 2].to_vec();
    }

    let tolerance = if tolerance_m.is_finite() {
        tolerance_m.max(0.0)
    } else {
        0.0
    };
    let mut keep = vec![false; count];
    keep[0] = true;
    keep[count - 1] = true;
    let mut ranges = vec![(0, count - 1)];

    while let Some((start, end)) = ranges.pop() {
        let mut farthest = 0.0;
        let mut farthest_index = start;
        for index in start + 1..end {
            let offset = index * 2;
            let distance = point_segment_distance_m(
                points[offset],
                points[offset + 1],
                points[start * 2],
                points[start * 2 + 1],
                points[end * 2],
                points[end * 2 + 1],
            );
            if distance > farthest {
                farthest = distance;
                farthest_index = index;
            }
        }
        if farthest > tolerance {
            keep[farthest_index] = true;
            ranges.push((start, farthest_index));
            ranges.push((farthest_index, end));
        }
    }

    let mut simplified = Vec::new();
    for (index, should_keep) in keep.into_iter().enumerate() {
        if should_keep {
            simplified.extend_from_slice(&points[index * 2..index * 2 + 2]);
        }
    }
    simplified
}

#[wasm_bindgen]
pub fn distance_to_route(lat: f64, lon: f64, route: &[f64]) -> f64 {
    let count = pair_count(route);
    if count == 0 {
        return f64::INFINITY;
    }
    if count == 1 {
        return point_segment_distance_m(lat, lon, route[0], route[1], route[0], route[1]);
    }

    (0..count - 1)
        .map(|index| {
            let offset = index * 2;
            point_segment_distance_m(
                lat,
                lon,
                route[offset],
                route[offset + 1],
                route[offset + 2],
                route[offset + 3],
            )
        })
        .fold(f64::INFINITY, f64::min)
}

#[cfg(test)]
mod tests {
    use super::{distance_to_route, simplify_route};

    #[test]
    fn simplification_keeps_only_the_endpoints_when_within_tolerance() {
        let route = [0.0, 0.0, 0.0, 0.001, 0.0, 0.002];
        assert_eq!(simplify_route(&route, 1.0), vec![0.0, 0.0, 0.0, 0.002]);
    }

    #[test]
    fn simplification_keeps_a_point_outside_tolerance() {
        let route = [0.0, 0.0, 0.001, 0.001, 0.0, 0.002];
        assert_eq!(simplify_route(&route, 50.0).len(), 6);
        assert_eq!(simplify_route(&route, 120.0).len(), 4);
    }

    #[test]
    fn empty_odd_and_single_point_inputs_are_safe() {
        assert!(simplify_route(&[], 10.0).is_empty());
        assert_eq!(simplify_route(&[1.0, 2.0, 3.0], 10.0), vec![1.0, 2.0]);
        assert_eq!(simplify_route(&[1.0, 2.0], 10.0), vec![1.0, 2.0]);
        assert!(distance_to_route(0.0, 0.0, &[]).is_infinite());
        assert!(distance_to_route(0.0, 0.0, &[1.0]).is_infinite());
        assert_eq!(distance_to_route(1.0, 2.0, &[1.0, 2.0, 3.0]), 0.0);
        assert_eq!(distance_to_route(1.0, 2.0, &[1.0, 2.0]), 0.0);
    }

    #[test]
    fn distance_is_measured_to_the_nearest_segment() {
        let route = [0.0, 0.0, 0.0, 0.002, 0.0, 0.004];
        let distance = distance_to_route(0.001, 0.001, &route);
        assert!((distance - 111.195).abs() < 0.1);
    }
}
