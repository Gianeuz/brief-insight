use std::cmp::Reverse;

// Only priorities cross JNI. Ties preserve the user's configured order.
pub(crate) fn order(priorities: &[i32]) -> Vec<i32> {
    let mut indices: Vec<_> = (0..priorities.len() as i32).collect();
    indices.sort_by_key(|&i| Reverse(priorities[i as usize]));
    indices
}

#[test]
fn stable_descending_order() {
    assert_eq!(order(&[0, 75, 75, i32::MIN, i32::MAX]), [4, 1, 2, 0, 3]);
    assert!(order(&[]).is_empty());
}
