// Pairs of Health Connect stage ID and whole minutes. Match the app's
// existing treatment of unknown stages (including awake-in-bed).
pub(crate) fn totals(pairs: &[i64]) -> Option<[i64; 5]> {
    let mut totals = [0i64; 5]; // actual, deep, REM, light, awake
    let mut stages = pairs.chunks_exact(2);
    for pair in &mut stages {
        let minutes = pair[1];
        if minutes < 0 {
            return None;
        }
        let index = match pair[0] {
            1 | 3 => 4, // awake or out of bed
            2 => 0,     // unspecified sleep
            4 => 3,     // light
            5 => 1,     // deep
            6 => 2,     // REM
            _ => continue,
        };
        totals[index] = totals[index].checked_add(minutes)?;
    }
    if !stages.remainder().is_empty() {
        return None;
    }
    totals[0] = totals[..4]
        .iter()
        .try_fold(0i64, |sum, &n| sum.checked_add(n))?;
    Some(totals)
}

#[test]
fn aggregates_and_rejects_malformed_batches() {
    assert_eq!(
        totals(&[1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 0, 9]),
        Some([21, 6, 7, 5, 6])
    );
    assert_eq!(totals(&[2]), None);
    assert_eq!(totals(&[2, -1]), None);
    assert_eq!(totals(&[2, i64::MAX, 4, 1]), None);
}
