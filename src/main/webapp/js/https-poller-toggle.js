(function() {
    var cb = document.querySelector('input[name="useHttpsPoller"][type="checkbox"]');
    if (!cb) return;

    var sections = document.querySelectorAll('.ssh-only-section');

    function toggle() {
        var hide = cb.checked;
        for (var i = 0; i < sections.length; i++) {
            sections[i].classList.toggle('jenkins-hidden', hide);
        }
    }

    cb.addEventListener('change', toggle);
    toggle();
})();
